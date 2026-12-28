$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$mod = Split-Path -Parent $PSScriptRoot
$core = Join-Path (Split-Path -Parent (Split-Path -Parent $mod)) 'starsector-core'

# Use only the color distribution of the ImageGen edit. Its larger canvas and
# shifted details must never move a native pixel or change the mount silhouette.
function Get-SwordToneSamples([Drawing.Bitmap] $Image, [int] $Stride) {
    $samples = @{ R = [Collections.Generic.List[byte]]::new()
                  G = [Collections.Generic.List[byte]]::new()
                  B = [Collections.Generic.List[byte]]::new() }
    for ($y = 0; $y -lt $Image.Height; $y += $Stride) {
        for ($x = 0; $x -lt $Image.Width; $x += $Stride) {
            $p = $Image.GetPixel($x, $y)
            if ($p.A -lt 128) { continue }
            $samples.R.Add($p.R)
            $samples.G.Add($p.G)
            $samples.B.Add($p.B)
        }
    }
    foreach ($channel in $samples.Values) { $channel.Sort() }
    return $samples
}

function Get-SwordToneMap($Original, $Grade) {
    $map = [byte[]]::new(256)
    $i = 0
    for ($v = 0; $v -lt 256; $v++) {
        $start = $i
        while ($i -lt $Original.Count -and $Original[$i] -le $v) { $i++ }
        $rank = ($start + $i) / (2.0 * $Original.Count)
        $sample = $Grade[[int][Math]::Round($rank * ($Grade.Count - 1))]
        # Blend in 40% of the grade, retaining the original edge contrast.
        $map[$v] = [byte][Math]::Round(0.6 * $v + 0.4 * $sample)
    }
    return ,$map
}

foreach ($mount in 'turret', 'hardpoint') {
    $stockPath = Join-Path $core "graphics/weapons/rift_cascade_${mount}_base.png"
    $gradePath = Join-Path $mod "graphics/source/left_hand_sword/$mount.png"
    $image = [Drawing.Bitmap]::new($stockPath)
    $edit = [Drawing.Bitmap]::new($gradePath)
    try {
        $original = Get-SwordToneSamples $image 1
        $grade = Get-SwordToneSamples $edit 8
        $red = Get-SwordToneMap $original.R $grade.R
        $green = Get-SwordToneMap $original.G $grade.G
        $blue = Get-SwordToneMap $original.B $grade.B
        for ($y = 0; $y -lt $image.Height; $y++) {
            for ($x = 0; $x -lt $image.Width; $x++) {
                $p = $image.GetPixel($x, $y)
                if ($p.A -eq 0) { continue }
                $image.SetPixel($x, $y, [Drawing.Color]::FromArgb($p.A, $red[$p.R], $green[$p.G], $blue[$p.B]))
            }
        }
        $path = Join-Path $mod "graphics/weapons/chief_navigator_left_hand_sword_$mount.png"
        $image.Save($path, [Drawing.Imaging.ImageFormat]::Png)
    } finally {
        $edit.Dispose()
        $image.Dispose()
    }
}
