/* Copyright (C) 2026 SFG545. Licensed under the Numa-Only License (OOL-1.0), see LICENSE-OOL. */

//! Opt-in hardware test: cargo test -p numa-adaptive-mix --test models -- --ignored
use numa_adaptive_mix::models::Models;

#[test]
#[ignore = "requires ONNX models and a hardware GPU; Beat This has no CPU fallback"]
fn beat_this_runs_on_webgpu_and_silence_does_not_invent_beats() {
    // Reproduce the stack budget of the adaptive-mix worker on Windows.
    std::thread::Builder::new()
        .stack_size(8 * 1024 * 1024)
        .spawn(check_silence)
        .expect("start model test worker")
        .join()
        .expect("model test worker failed");
}

fn check_silence() {
    let models = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../../models");
    let mut models = Models::new(&models).unwrap();
    let silence = vec![0.0f32; 44100 * 5];
    assert_eq!(
        models.beats(&silence).unwrap_err(),
        "Beat This found fewer than eight beats"
    );
    let audio = earmark::AudioBuffer::new(vec![silence.clone(), silence], 44100).unwrap();
    let vocals = models.vocals(&audio).expect("run vocal inference");
    assert!(!vocals.is_empty());
    assert!(vocals.iter().all(|&strength| strength == 0.0));
}
