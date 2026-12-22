# Concept B2 mock thumbnail credits

All thumbnails in `prototypes/assets/thumbs/` are **local 640×360 JPEGs** used only as mock video stills in the design-lab prototype. The app never fetches them at runtime; no external requests are made by the preview. They are not shipped in the Android app; real library thumbnails will be generated from the user's own media in implementation.

| File | Source | Notes |
|---|---|---|
| `monsoon-letters.jpg` | Generated for this design mock with FreePi `generate_image` (original AI-generated cinematic still) | Photoreal rain-soaked street, couple under umbrella |
| `atlas-of-dust.jpg` | Generated for this design mock with FreePi `generate_image` (original AI-generated cinematic still) | Desert dunes with off-road vehicle |
| `night-market.jpg` | Crop/re-grade of the generated `monsoon-letters` source | Focused on the warm street/rickshaw side |
| `signal-lost-s02e04.jpg` | `https://picsum.photos/seed/skplayer32/640/360` (Lorem Picsum; image served from Unsplash) | Used under the Unsplash License for prototype mockups |
| `signal-lost-s02e03.jpg` | `https://picsum.photos/seed/skplayer16/640/360` (Lorem Picsum; image served from Unsplash) | Used under the Unsplash License for prototype mockups |
| `studio-session.jpg` | `https://picsum.photos/seed/skplayer23/640/360` (Lorem Picsum; image served from Unsplash) | Used under the Unsplash License for prototype mockups |
| `coastline.jpg` | `https://picsum.photos/seed/skplayer37/640/360` (Lorem Picsum; image served from Unsplash) | Used under the Unsplash License for prototype mockups |
| `field-notes.jpg` | `https://picsum.photos/seed/skplayer25/640/360` (Lorem Picsum; image served from Unsplash) | Used under the Unsplash License for prototype mockups |

All files were resized/compressed locally (640×360, progressive JPEG, ~20–67 KB each). For a public/commercial release of a design mock, replace the Lorem Picsum stills with owner-shot or commissioned assets.
