# Custom MovieOrbit Advertising Specification

- Optional 1 pre-roll before movie playback.
- First mid-roll becomes eligible at **10:00 of actual movie content time**.
- Maximum **3 mid-roll breaks** per playback session.
- **Zero mid-rolls in the final 10:00** of movie runtime.
- Minimum **12:00** spacing between mid-rolls; media-timeline tracking prevents seek-bypass and duplicate triggers on backward seek or app restart.
- Zero-config resilience: when no campaign or CDN is configured, playback proceeds cleanly without ads.
