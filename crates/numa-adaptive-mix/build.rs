/* Copyright (C) 2026 SFG545. Licensed under the Numa-Only License (OOL-1.0), see LICENSE-OOL. */

use std::{env, fs, io, path::PathBuf};

// Without symlink privileges ort-sys only copies DLLs beside the worker.
// Windows also needs them beside the standalone test and example binaries.
fn stage_windows_runtime() -> io::Result<()> {
    let out = PathBuf::from(env::var_os("OUT_DIR").expect("Cargo OUT_DIR"));
    let profile = out.ancestors().nth(3).expect("Cargo profile directory");
    for name in ["webgpu_dawn.dll", "dxcompiler.dll", "dxil.dll"] {
        let source = profile.join(name);
        if !source.is_file() {
            continue;
        }
        for dir in ["deps", "examples"] {
            let destination = profile.join(dir).join(name);
            if !destination.try_exists()? {
                fs::create_dir_all(profile.join(dir))?;
                if fs::hard_link(&source, &destination).is_err() {
                    fs::copy(&source, &destination)?;
                }
            }
            println!("cargo:rerun-if-changed={}", destination.display());
        }
    }
    Ok(())
}

fn main() {
    println!("cargo:rerun-if-changed=src/msvc_stl_compat.cpp");
    let windows = env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows");
    if windows && cfg!(feature = "desktop") {
        stage_windows_runtime().expect("stage WebGPU libraries for Windows tests and examples");
    }
    if windows
        && env::var("CARGO_CFG_TARGET_ENV").as_deref() == Ok("msvc")
        && env::var("CARGO_CFG_TARGET_ARCH").as_deref() == Ok("x86_64")
    {
        let mut compat = cc::Build::new();
        compat
            .cpp(true)
            .std("c++17")
            .file("src/msvc_stl_compat.cpp");
        // Keep the STL shims inlined even when the Rust test harness is unoptimized.
        if env::var("OPT_LEVEL").as_deref() == Ok("0") {
            compat.opt_level(2);
        }
        compat.compile("numa_msvc_stl_compat");
    }
    if env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("linux") {
        println!("cargo:rustc-link-arg=-Wl,-rpath,$ORIGIN");
    }
}
