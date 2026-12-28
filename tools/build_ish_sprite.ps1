$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$mod = Split-Path -Parent $PSScriptRoot
$core = Join-Path (Split-Path -Parent (Split-Path -Parent $mod)) 'starsector-core'
$facet = Get-Content -Raw -LiteralPath (Join-Path $core 'data/hulls/facet.ship') | ConvertFrom-Json
$skin = Get-Content -Raw -LiteralPath (Join-Path $mod 'data/hulls/skins/chief_navigator_time_freeze_facet.skin') | ConvertFrom-Json
if ($skin.spriteName -ne 'graphics/ships/odyssey_bosses/chief_navigator_ish.png') {
    throw 'Check the Ish skin before rebuilding the sprite.'
}

# The supplied PNG has a native-size Facet centered on a larger transparent
# canvas. Copy its exact pixels, including the translucent edges and vanes.
$source = [Drawing.Bitmap]::new((Join-Path $mod 'graphics/source/ish/ish.png'))
try {
    $bounds = [Drawing.Rectangle]::new(475, 620, 147, 192)
    if ($source.Width -ne 1098 -or $source.Height -ne 1433 -or
        $facet.width -ne $bounds.Width -or $facet.height -ne $bounds.Height) {
        throw 'Check the supplied Ish canvas and native Facet dimensions.'
    }
    $hull = $source.Clone($bounds, [Drawing.Imaging.PixelFormat]::Format32bppArgb)
    try {
        $hull.Save((Join-Path $mod $skin.spriteName), [Drawing.Imaging.ImageFormat]::Png)
    } finally {
        $hull.Dispose()
    }
} finally {
    $source.Dispose()
}
