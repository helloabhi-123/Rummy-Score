# Approved RummyScore artwork

## Transparent About illustration for 1.1.0

`rummyscore_about_transparent.png` is the 1254 × 1254 RGBA cutout used in Settings/About. A copy is consumed from `app/src/main/res/drawable-nodpi/`. The original framed image remains available as source/reference. The built-in image_gen tool removed the square backdrop and outer frame on 2026-12-04; no CLI fallback was used. The PNG corner alpha was checked as 0.

Prompt:

Use case: background-extraction. Edit target is the provided existing RummyScore About illustration. Remove the entire burgundy square backdrop AND the outer rounded-square gold frame, leaving a clean isolated cutout of the central gold RUMMY SCORE scoreboard, crown, fan of five playing cards, player/round/total table and gold-black pen. Preserve the central artwork identity, warm gold/red materials, exact RUMMY SCORE lettering, headings, P1-P4 labels and existing numbers. Keep the board surface opaque; transparent alpha everywhere outside the central cards/crown/scoreboard/pen silhouette, including gaps. No replacement background, no checkerboard painted into pixels, no new text or elements. Full object centered with comfortable transparent margin and clean antialiased edges for use on both white and dark green Android About cards. Output one transparent PNG.

The three supplied designs were adapted with the built-in image_gen tool on 2026-12-04. The generated PNGs preserve the reference compositions with adjusted framing and backgrounds. App name remains RummyScore.

| Workspace asset | Use |
| --- | --- |
| `rummyscore_launcher.png` | Padded crown/four-cards artwork for adaptive standard/round launcher icons, toolbar and splash |
| `rummyscore_king.png` | King artwork on the dashboard |
| `rummyscore_score_art.png` | Original framed score-table illustration retained as reference; replaced in About by the transparent cutout above |

Copies consumed by Android are in `app/src/main/res/drawable-nodpi/`. All images use proportional fit inside the app. The Android monochrome icon uses a compact native crown/cards silhouette. Launch backgrounds are deep green, with no artificial splash delay.

## Prompt set

The built-in image tool received the user's three images as edit references. Each call produced one asset.

### Launcher prompt

Edit the SECOND of the three user-provided RummyScore images (gold crown over four suit cards, clipboard and red ribbon on emerald background) into ONE Android launcher-ready square bitmap. Preserve this specific artwork, its premium green/gold/red identity and arrangement as closely as possible, do not invent a new logo. Keep the complete central emblem clearly legible with no text added. Fit the entire square badge into the central 62 percent of the canvas, with generous solid deep emerald #101A17 margin around it on all four sides so circular and rounded Android launcher masks do not crop the crown, cards or ribbon. Remove only the original outer black corners and extend the deep emerald margin cleanly. Output a single high-quality 1024x1024 square app icon asset, not a mockup, no phone, no multiple variants, no labels.

### King prompt

Edit target is the user's original KING artwork, the first of their three supplied RummyScore images: a gold-crowned bearded king, emerald cloak, two aces, chips, score clipboard, gold shield and green ribbon on a dark emerald/navy square. Prepare ONE clean square in-app brand image by preserving that exact composition and identity as closely as possible. Retain all those original objects, colors and framing. No new text or wordmark, no additional objects, no phone/mockup/asset sheet. Remove outer black corners outside the rounded gold border by extending a matching deep emerald background. Fit all artwork within the canvas with a small safe margin; no cropping of crown, face or clipboard. This asset is for an Android home/about image using proportional fit. Return a single high-resolution square bitmap.

### About illustration prompt

Edit target is the user's original THIRD RummyScore image: square gold-bordered burgundy scoreboard, playing cards 10/J/Q/K/A behind a crown, RUMMY SCORE lettering, a table with Player/Round/Total headings and sample P1-P4 values, and gold/black pen. Prepare ONE clean square in-app About artwork, preserving that original graphic, lettering, sample numbers and color palette as closely as possible. The artwork is illustrative branding, not a new real-game screenshot. Retain original objects and composition, no phone/mockup/additional labels. Fit full gold outer border inside a small dark burgundy margin so nothing is cropped, replacing black outer corners with matching burgundy. Output one high-resolution square bitmap only.
