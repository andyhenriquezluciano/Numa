/* Copyright (C) 2026 SFG545. Licensed under the Numa-Only License (OOL-1.0), see LICENSE-OOL. */
use serde_json::json;

#[test]
fn queue_session_matches_isolated_pair_planner() {
    let input = json!({
        "analysis": {"duration": 150, "bpm": 140, "key": "C major"},
        "nextAnalysis": {"duration": 145, "bpm": 138, "key": "A minor"},
        "duration": 150, "nextDuration": 145
    });
    let live = numa_transition_planner::invoke("live", &input).unwrap();
    let expected = numa_transition_planner::invoke("native", &input).unwrap();
    let mut session = numa_transition_planner::PlannerSession::new().unwrap();
    assert_eq!(session.invoke("live", &input).unwrap(), live);
    assert_eq!(session.invoke("native", &input).unwrap(), expected);
    assert_eq!(session.invoke("native", &input).unwrap(), expected);
}
