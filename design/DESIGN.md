# Design: dark glass

Dark, iPhone-style glass panels over a dark wallpaper. Requested by the owner; replaces the film leader design (`mockup-v2.html`, `DESIGN-v2.md`).

- **Glass is baked, not live.** Android 11 has no window or view blur API, and the projector has 1 GB RAM. `wall-blur.jpg` is the wallpaper blurred and brightened in advance; each panel draws its own slice of it. In the Android app, draw each panel once to a bitmap. Changing the wallpaper means rebuilding both images.
- **A panel is four layers:** blurred slice, dark tint, a soft bent edge showing displaced wallpaper, and a 2px light rim brightest at top left and bottom right.
- **Focus:** large panels turn blue with a 4px white border and grow 3-5%. App icons get a white ring and grow. Pills and list rows turn white with dark text.
- **Type:** Inter (OFL, bundled), because Apple's San Francisco font is not licensed for this. Nothing below 24px on the 1280x720 stage.
- **Shape:** panels 34-40px corners, inner rows 24-28px, icons 23% of their width.
- **App icons:** each app's own square icon, never recoloured, slightly dimmed until selected.
- **Home:** clock and HDMI, all apps, settings on top; share and browser in the middle; up to five favourite apps in the dock.
- **Motion:** 0.28s on focus, 0.5s when a shared picture opens. None when reduced motion is on.
