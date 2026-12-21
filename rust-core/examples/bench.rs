//! Host microbenchmark for the pure Rust core (no JNI boundary).
//!
//! Run with: cargo run --release --example bench -- [iterations]

use smsforwarder_core::{build_request_url, is_supported_sender_type, redact_request_url};
use std::hint::black_box;
use std::time::Instant;

const ROUNDS: usize = 7;

fn bench<F>(name: &str, iterations: usize, mut op: F) -> (String, f64)
where
    F: FnMut() -> u64,
{
    let warmup = (iterations / 2).max(1_000);
    let mut acc = 0u64;
    for _ in 0..warmup {
        acc = acc.wrapping_mul(31).wrapping_add(op());
    }
    black_box(acc);

    let mut samples = Vec::with_capacity(ROUNDS);
    for _ in 0..ROUNDS {
        acc = 0;
        let start = Instant::now();
        for _ in 0..iterations {
            acc = acc.wrapping_mul(31).wrapping_add(op());
        }
        let elapsed = start.elapsed();
        black_box(acc);
        samples.push(elapsed.as_nanos() as f64 / iterations as f64);
    }
    samples.sort_by(|a, b| a.partial_cmp(b).unwrap());
    let median = samples[ROUNDS / 2];
    println!("rust_pure,{name},{median:.2},{iterations},{ROUNDS}");
    (name.to_owned(), median)
}

fn main() {
    let iterations: usize = std::env::args()
        .nth(1)
        .and_then(|s| s.parse().ok())
        .unwrap_or(2_000_000);
    println!("impl,operation,ns_per_op,iterations,rounds");

    let max_key = black_box("scx-12345-AbCdEf");
    let sc3_key = black_box("sctp12345tRustPilotDummy");
    let turbo_key = black_box("SCT12345TRustPilotDummy");
    let invalid_max = black_box("scx-0-abc");

    let max_url = build_request_url(max_key).unwrap();
    let sc3_url = build_request_url(sc3_key).unwrap();
    let turbo_url = build_request_url(turbo_key).unwrap();

    bench("url_max", iterations, || {
        build_request_url(black_box(max_key)).unwrap().len() as u64
    });
    bench("url_sc3", iterations, || {
        build_request_url(black_box(sc3_key)).unwrap().len() as u64
    });
    bench("url_turbo", iterations, || {
        build_request_url(black_box(turbo_key)).unwrap().len() as u64
    });
    bench("url_invalid_max", iterations, || {
        build_request_url(black_box(invalid_max))
            .err()
            .map(|e| e.message().len() as u64)
            .unwrap_or(0)
    });

    bench("redact_max", iterations, || {
        redact_request_url(black_box(&max_url)).len() as u64
    });
    bench("redact_sc3", iterations, || {
        redact_request_url(black_box(&sc3_url)).len() as u64
    });
    bench("redact_turbo", iterations, || {
        redact_request_url(black_box(&turbo_url)).len() as u64
    });

    bench("allowlist_6", iterations, || {
        is_supported_sender_type(black_box(6)) as u64
    });
    bench("allowlist_8", iterations, || {
        is_supported_sender_type(black_box(8)) as u64
    });
    bench("allowlist_3_rejected", iterations, || {
        is_supported_sender_type(black_box(3)) as u64
    });
}
