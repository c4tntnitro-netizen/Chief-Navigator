# Left Hand Sword artwork

The two transparent ImageGen edits in this folder supply the palette for the turret and hardpoint. Both use the installed Rift Cascade Emitter artwork as the edit target. The hardpoint also uses the edited turret as a color reference.

Run `tools/build_left_hand_sword_sprites.ps1` from the installed mod. It samples each edit's color distribution and applies 40% of that change to the corresponding mount while keeping the original pixel positions and alpha. Only the two Sword base sprites are exported.

- `graphics/weapons/chief_navigator_left_hand_sword_turret.png`
- `graphics/weapons/chief_navigator_left_hand_sword_hardpoint.png`

The weapon definition `data/weapons/chief_navigator_longinius_shard.wpn` references the stock glow masks directly. Both muzzle offsets match `riftcascade.wpn`.

## Turret prompt

Use case: precise-object-edit. Color grade the attached VERY SMALL existing pixel-art turret sprite for a game mod. This image is the edit target, not a reference for a new design. The user only wants a light adjustment of the original sprite. Keep its exact silhouette, contours, outline, internal linework, mounting footprint, every layered rib and highlight, facing up, distance to top of canvas, and existing transparent padding on a square canvas. The gun is only about HALF the width of the square, surrounded by transparent space. Treat the original as locked pixel art. Make just a delicate color adjustment: gently deepen the lilac midtones toward smoky dark pewter and cool shadowed steel by about 15–20 percent, leave the pale pearly lavender specular edges and the narrow light spine bright. Preserve strong contrast, the original deeply shaded notches and the original pixel clusters. Same object at same scale and position and angle. All changes should be subtle enough that it immediately looks like the same art. Do not redraw it, invent geometry, add extra detailing or glow, crop, rotate, add a backdrop, lettering, shadow or colored outline. Transparent background only.

## Hardpoint prompt

Use case: precise-object-edit. Image 1 is the edit target, a VERY SMALL existing 40x72 hardpoint sprite for a game mod. Image 2 is the finished turret recolor to match, ONLY a palette reference. Apply a delicate, slightly darker color grade to image 1, preserving the hardpoint's existing long, narrow silhouette with indented side edges and mechanical base exactly as seen in image 1. Keep all of image 1's pixel-art detail, ribs, highlights, proportions, position, top margin and angle. Image 1 must still look like the original sprite. Treat the image 1 geometry as locked. Cool pewter shadows and slightly deeper smoky steel lilac midtones, about 15–20% darker, with crisp pale pearly lavender edges and a light spine like the image 2 color grade. Strictly a very subtle color change to this existing sprite. Upright, same facing. Do not draw a turret, add things, change mounting parts, invent geometry or redesign anything. No glow effect, no background, lettering, cropping or added outline. Keep original transparent alpha and aspect ratio. Return a single isolated tall hardpoint sprite based only on image 1.
