//! Glossy Audio Processing - High-performance audio DSP in Rust
//! Ported from Kotlin VolumeNormalizationAudioProcessor and StereoWidenerAudioProcessor

use jni::objects::{JClass, JObject};
use jni::sys::{jboolean, jbyteArray, jint, jlong, jfloat};
use jni::JNIEnv;
use std::os::raw::c_void;

/// PCM encoding constants (matching Android's C.ENCODING_*)
#[repr(i32)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PcmEncoding {
    Invalid = 0,
    Pcm16Bit = 2,   // ENCODING_PCM_16BIT
    Pcm24Bit = 3,   // ENCODING_PCM_24BIT
    Pcm32Bit = 4,   // ENCODING_PCM_32BIT
    PcmFloat = 5,   // ENCODING_PCM_FLOAT
}

impl From<i32> for PcmEncoding {
    fn from(v: i32) -> Self {
        match v {
            2 => PcmEncoding::Pcm16Bit,
            3 => PcmEncoding::Pcm24Bit,
            4 => PcmEncoding::Pcm32Bit,
            5 => PcmEncoding::PcmFloat,
            _ => PcmEncoding::Invalid,
        }
    }
}

/// Audio format configuration
#[repr(C)]
#[derive(Debug, Clone, Copy)]
pub struct AudioFormat {
    pub sample_rate: i32,
    pub channel_count: i32,
    pub encoding: i32,
}

/// Gain state for volume normalization
#[repr(C)]
#[derive(Debug, Clone, Copy)]
pub struct GainState {
    pub target_gain_mb: i32,
    pub linear_gain: f64,
}

impl Default for GainState {
    fn default() -> Self {
        Self {
            target_gain_mb: 0,
            linear_gain: 1.0,
        }
    }
}

/// Volume Normalization Processor State
#[repr(C)]
pub struct VolumeNormalizationProcessor {
    sample_rate: i32,
    channel_count: i32,
    encoding: PcmEncoding,
    bytes_per_sample: i32,
    is_active: bool,
    enabled: bool,
    current_gain: GainState,
    output_buffer: Vec<u8>,
    input_ended: bool,
}

impl VolumeNormalizationProcessor {
    pub fn new() -> Self {
        Self {
            sample_rate: 0,
            channel_count: 0,
            encoding: PcmEncoding::Invalid,
            bytes_per_sample: 0,
            is_active: false,
            enabled: false,
            current_gain: GainState::default(),
            output_buffer: Vec::new(),
            input_ended: false,
        }
    }

    fn bytes_per_sample(encoding: PcmEncoding) -> i32 {
        match encoding {
            PcmEncoding::Pcm16Bit => 2,
            PcmEncoding::Pcm24Bit => 3,
            PcmEncoding::Pcm32Bit => 4,
            PcmEncoding::PcmFloat => 4,
            _ => 0,
        }
    }

    pub fn configure(&mut self, format: AudioFormat) -> Result<AudioFormat, &'static str> {
        self.sample_rate = format.sample_rate;
        self.channel_count = format.channel_count;
        self.encoding = format.encoding.into();
        self.bytes_per_sample = Self::bytes_per_sample(self.encoding);
        
        if self.bytes_per_sample == 0 {
            return Err("Unsupported audio format");
        }

        self.is_active = true;
        Ok(format)
    }

    pub fn set_enabled(&mut self, enabled: bool) {
        self.enabled = enabled;
    }

    pub fn set_target_gain(&mut self, gain_mb: i32) {
        if self.current_gain.target_gain_mb != gain_mb {
            // Convert millibels to linear gain: 10^(gain_mb / 2000)
            self.current_gain.linear_gain = 10.0_f64.powf(gain_mb as f64 / 2000.0);
            self.current_gain.target_gain_mb = gain_mb;
        }
    }

    pub fn queue_input(&mut self, input: &[u8]) {
        if input.is_empty() {
            return;
        }

        let apply_gain = self.enabled && self.current_gain.target_gain_mb != 0;
        let gain = self.current_gain.linear_gain;
        let sample_count = input.len() / self.bytes_per_sample as usize;

        // Ensure output buffer has enough capacity
        if self.output_buffer.capacity() < input.len() {
            self.output_buffer.resize(input.len(), 0);
        } else {
            self.output_buffer.clear();
            self.output_buffer.resize(input.len(), 0);
        }

        // Process based on encoding
        match self.encoding {
            PcmEncoding::Pcm16Bit => self.process_pcm16(input, sample_count, apply_gain, gain),
            PcmEncoding::Pcm24Bit => self.process_pcm24(input, sample_count, apply_gain, gain),
            PcmEncoding::Pcm32Bit => self.process_pcm32(input, sample_count, apply_gain, gain),
            PcmEncoding::PcmFloat => self.process_pcm_float(input, sample_count, apply_gain, gain as f32),
            _ => {
                // Unsupported - copy as-is
                self.output_buffer.copy_from_slice(input);
            }
        }
    }

    fn process_pcm16(&mut self, input: &[u8], sample_count: usize, apply_gain: bool, gain: f64) {
        let input_i16 = unsafe {
            std::slice::from_raw_parts(input.as_ptr() as *const i16, sample_count)
        };
        let output_i16 = unsafe {
            std::slice::from_raw_parts_mut(self.output_buffer.as_mut_ptr() as *mut i16, sample_count)
        };

        if apply_gain {
            for i in 0..sample_count {
                let sample = input_i16[i] as f64;
                let processed = (sample * gain).clamp(-32768.0, 32767.0) as i16;
                output_i16[i] = processed;
            }
        } else {
            output_i16.copy_from_slice(input_i16);
        }
    }

    fn process_pcm24(&mut self, input: &[u8], sample_count: usize, apply_gain: bool, gain: f64) {
        let output = &mut self.output_buffer;
        
        for i in 0..sample_count {
            let base = i * 3;
            // Read 24-bit little-endian
            let b0 = input[base] as i32;
            let b1 = input[base + 1] as i32;
            let b2 = input[base + 2] as i32;
            let sample = (b2 << 16) | (b1 << 8) | (b0 & 0xFF);
            
            // Sign extend from 24-bit
            let sample = if sample & 0x800000 != 0 {
                sample | 0xFF000000
            } else {
                sample
            };

            let processed = if apply_gain {
                ((sample as f64 * gain).clamp(-8388608.0, 8388607.0) as i32) & 0xFFFFFF
            } else {
                sample & 0xFFFFFF
            };

            output[base] = (processed & 0xFF) as u8;
            output[base + 1] = ((processed >> 8) & 0xFF) as u8;
            output[base + 2] = ((processed >> 16) & 0xFF) as u8;
        }
    }

    fn process_pcm32(&mut self, input: &[u8], sample_count: usize, apply_gain: bool, gain: f64) {
        let input_i32 = unsafe {
            std::slice::from_raw_parts(input.as_ptr() as *const i32, sample_count)
        };
        let output_i32 = unsafe {
            std::slice::from_raw_parts_mut(self.output_buffer.as_mut_ptr() as *mut i32, sample_count)
        };

        if apply_gain {
            for i in 0..sample_count {
                let sample = input_i32[i] as f64;
                let processed = (sample * gain).clamp(-2147483648.0, 2147483647.0) as i32;
                output_i32[i] = processed;
            }
        } else {
            output_i32.copy_from_slice(input_i32);
        }
    }

    fn process_pcm_float(&mut self, input: &[u8], sample_count: usize, apply_gain: bool, gain: f32) {
        let input_f32 = unsafe {
            std::slice::from_raw_parts(input.as_ptr() as *const f32, sample_count)
        };
        let output_f32 = unsafe {
            std::slice::from_raw_parts_mut(self.output_buffer.as_mut_ptr() as *mut f32, sample_count)
        };

        if apply_gain {
            for i in 0..sample_count {
                let processed = (input_f32[i] * gain).clamp(-1.0, 1.0);
                output_f32[i] = processed;
            }
        } else {
            output_f32.copy_from_slice(input_f32);
        }
    }

    pub fn get_output(&mut self) -> &[u8] {
        &self.output_buffer
    }

    pub fn queue_end_of_stream(&mut self) {
        self.input_ended = true;
    }

    pub fn is_ended(&self) -> bool {
        self.input_ended && self.output_buffer.is_empty()
    }

    pub fn flush(&mut self) {
        self.output_buffer.clear();
        self.input_ended = false;
    }

    pub fn reset(&mut self) {
        self.flush();
        self.sample_rate = 0;
        self.channel_count = 0;
        self.encoding = PcmEncoding::Invalid;
        self.bytes_per_sample = 0;
        self.is_active = false;
        // Note: Don't reset enabled or current_gain - they are controlled by the service
    }

    pub fn is_active(&self) -> bool {
        self.is_active
    }
}

/// Stereo Widener Processor State
#[repr(C)]
pub struct StereoWidenerProcessor {
    width: f32,
    channel_count: i32,
    encoding: PcmEncoding,
    is_active: bool,
    output_buffer: Vec<u8>,
    input_ended: bool,
}

impl StereoWidenerProcessor {
    pub fn new() -> Self {
        Self {
            width: 1.0,
            channel_count: 0,
            encoding: PcmEncoding::Invalid,
            is_active: false,
            output_buffer: Vec::new(),
            input_ended: false,
        }
    }

    pub fn configure(&mut self, format: AudioFormat) -> Result<AudioFormat, &'static str> {
        self.channel_count = format.channel_count;
        self.encoding = format.encoding.into();

        if self.encoding != PcmEncoding::Pcm16Bit || self.channel_count > 2 {
            return Err("Unsupported audio format - only stereo PCM 16-bit supported");
        }

        self.is_active = true;
        Ok(format)
    }

    pub fn set_width(&mut self, width: f32) {
        self.width = width.clamp(1.0, 2.0);
    }

    pub fn queue_input(&mut self, input: &[u8]) {
        if input.is_empty() {
            return;
        }

        let input_size = input.len();
        let sample_count = input_size / 2; // 2 bytes per sample for PCM16

        if self.output_buffer.capacity() < input_size {
            self.output_buffer.resize(input_size, 0);
        } else {
            self.output_buffer.clear();
            self.output_buffer.resize(input_size, 0);
        }

        let input_i16 = unsafe {
            std::slice::from_raw_parts(input.as_ptr() as *const i16, sample_count)
        };
        let output_i16 = unsafe {
            std::slice::from_raw_parts_mut(self.output_buffer.as_mut_ptr() as *mut i16, sample_count)
        };

        let width_now = self.width;

        match self.channel_count {
            2 => {
                // Process stereo pairs
                for i in (0..sample_count).step_by(2) {
                    let left = input_i16[i] as f32;
                    let right = input_i16[i + 1] as f32;

                    // Mid-side decomposition
                    let mid = (left + right) * 0.5;
                    let side = (left - right) * 0.5 * width_now;

                    let mut out_left = mid + side;
                    let mut out_right = mid - side;

                    // Clamp with symmetric scaling to preserve stereo balance
                    let peak = out_left.abs().max(out_right.abs());
                    if peak > 32767.0 {
                        let scale = 32767.0 / peak;
                        out_left *= scale;
                        out_right *= scale;
                    }

                    output_i16[i] = out_left.clamp(-32768.0, 32767.0) as i16;
                    output_i16[i + 1] = out_right.clamp(-32768.0, 32767.0) as i16;
                }
            }
            _ => {
                // Mono - pass through unchanged
                output_i16.copy_from_slice(input_i16);
            }
        }
    }

    pub fn get_output(&mut self) -> &[u8] {
        &self.output_buffer
    }

    pub fn queue_end_of_stream(&mut self) {
        self.input_ended = true;
    }

    pub fn is_ended(&self) -> bool {
        self.input_ended && self.output_buffer.is_empty()
    }

    pub fn flush(&mut self) {
        self.output_buffer.clear();
        self.input_ended = false;
    }

    pub fn reset(&mut self) {
        self.flush();
        self.channel_count = 0;
        self.encoding = PcmEncoding::Invalid;
        self.is_active = false;
    }

    pub fn is_active(&self) -> bool {
        self.is_active
    }
}

// JNI bindings for VolumeNormalizationProcessor

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeCreate(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    let processor = Box::new(VolumeNormalizationProcessor::new());
    Box::into_raw(processor) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeConfigure(
    mut env: JNIEnv,
    _class: JClass,
    ptr: jlong,
    sample_rate: jint,
    channel_count: jint,
    encoding: jint,
) -> jboolean {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    let format = AudioFormat {
        sample_rate,
        channel_count,
        encoding,
    };
    
    match processor.configure(format) {
        Ok(_) => 1,
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeSetEnabled(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
    enabled: jboolean,
) {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    processor.set_enabled(enabled != 0);
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeSetTargetGain(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
    gain_mb: jint,
) {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    processor.set_target_gain(gain_mb);
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeQueueInput(
    mut env: JNIEnv,
    _class: JClass,
    ptr: jlong,
    input_buffer: jbyteArray,
) {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    let input = env.convert_byte_array(input_buffer).unwrap_or_default();
    processor.queue_input(&input);
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeGetOutput(
    mut env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) -> jbyteArray {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    let output = processor.get_output();
    env.byte_array_from_slice(output).unwrap_or_default().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeQueueEndOfStream(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    processor.queue_end_of_stream();
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeIsEnded(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) -> jboolean {
    let processor = unsafe { &*(ptr as *const VolumeNormalizationProcessor) };
    if processor.is_ended() { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeFlush(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    processor.flush();
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeReset(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    let processor = unsafe { &mut *(ptr as *mut VolumeNormalizationProcessor) };
    processor.reset();
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeIsActive(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) -> jboolean {
    let processor = unsafe { &*(ptr as *const VolumeNormalizationProcessor) };
    if processor.is_active() { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_VolumeNormalizationAudioProcessor_00024Companion_nativeDestroy(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    if ptr != 0 {
        unsafe { Box::from_raw(ptr as *mut VolumeNormalizationProcessor) };
    }
}

// JNI bindings for StereoWidenerProcessor

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeCreate(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    let processor = Box::new(StereoWidenerProcessor::new());
    Box::into_raw(processor) as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeConfigure(
    mut env: JNIEnv,
    _class: JClass,
    ptr: jlong,
    sample_rate: jint,
    channel_count: jint,
    encoding: jint,
) -> jboolean {
    let processor = unsafe { &mut *(ptr as *mut StereoWidenerProcessor) };
    let format = AudioFormat {
        sample_rate,
        channel_count,
        encoding,
    };
    
    match processor.configure(format) {
        Ok(_) => 1,
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeSetWidth(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
    width: jfloat,
) {
    let processor = unsafe { &mut *(ptr as *mut StereoWidenerProcessor) };
    processor.set_width(width);
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeQueueInput(
    mut env: JNIEnv,
    _class: JClass,
    ptr: jlong,
    input_buffer: jbyteArray,
) {
    let processor = unsafe { &mut *(ptr as *mut StereoWidenerProcessor) };
    let input = env.convert_byte_array(input_buffer).unwrap_or_default();
    processor.queue_input(&input);
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeGetOutput(
    mut env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) -> jbyteArray {
    let processor = unsafe { &mut *(ptr as *mut StereoWidenerProcessor) };
    let output = processor.get_output();
    env.byte_array_from_slice(output).unwrap_or_default().into_raw()
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeQueueEndOfStream(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    let processor = unsafe { &mut *(ptr as *mut StereoWidenerProcessor) };
    processor.queue_end_of_stream();
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeIsEnded(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) -> jboolean {
    let processor = unsafe { &*(ptr as *const StereoWidenerProcessor) };
    if processor.is_ended() { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeFlush(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    let processor = unsafe { &mut *(ptr as *mut StereoWidenerProcessor) };
    processor.flush();
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeReset(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    let processor = unsafe { &mut *(ptr as *mut StereoWidenerProcessor) };
    processor.reset();
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeIsActive(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) -> jboolean {
    let processor = unsafe { &*(ptr as *const StereoWidenerProcessor) };
    if processor.is_active() { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_jay_glossy_playback_audio_StereoWidenerAudioProcessor_00024Companion_nativeDestroy(
    _env: JNIEnv,
    _class: JClass,
    ptr: jlong,
) {
    if ptr != 0 {
        unsafe { Box::from_raw(ptr as *mut StereoWidenerProcessor) };
    }
}