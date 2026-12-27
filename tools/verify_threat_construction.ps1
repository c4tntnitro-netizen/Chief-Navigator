param([string]$LegacyGameRoot, [string]$Jar)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$game = $root
while ($game -and !(Test-Path -LiteralPath (Join-Path $game 'jdk-23+7\bin\javac.exe'))) {
    $game = Split-Path $game -Parent
}
if (!$game) { throw 'Cannot locate the game JDK.' }
if (!$LegacyGameRoot) { $LegacyGameRoot = "$game-RC7" }
if (!$Jar) {
    $selected = (Get-Content -LiteralPath "$root\mod_info.json" -Raw | ConvertFrom-Json).jars[0]
    $Jar = Join-Path $root $selected
}
$Jar = (Resolve-Path -LiteralPath $Jar).Path
$jdk = Join-Path $game 'jdk-23+7\bin'
$stage = Join-Path $root ('out_build_staging\' + [Guid]::NewGuid().ToString('N'))
. (Join-Path $PSScriptRoot 'install_build_jar.ps1')
$suites = @('GautamaDurabilityRegression', 'chiefnavigator.quest.UngaikyoConstructionSmokeRegression',
            'ThreatxusFabricationRegression', 'GautamaConstructionRegression')
$sources = @($suites + @('ThreatSpawnCheck', 'WallResearchRegression', 'ExodusPlagueRegression') |
    ForEach-Object { 'tools\' + ($_ -split '\.')[-1] + '.java' })
$deps = "$Jar;$game\mods\Combat Chatter\jars\CombatChatter.jar;$game\mods\GraphicsLib\jars\Graphics.jar"

Push-Location $root
try {
    $entries = & "$jdk\jar.exe" tf $Jar
    if ($LASTEXITCODE -ne 0 -or $entries -match '^com/fs/starfarer/api/' -or
            $entries -notcontains 'chiefnavigator/compat/ThreatConstruction.class') {
        throw 'Expected a Chief Navigator JAR with the bridge and no game API classes.'
    }
    New-Item -ItemType Directory -Path "$stage\empty" -Force | Out-Null
    & "$jdk\javac.exe" --release 17 -encoding UTF-8 -sourcepath "$stage\empty" -d "$stage\tests" `
        -cp "$deps;$game\starsector-core\*" @sources
    if ($LASTEXITCODE -ne 0) { throw 'Construction tests failed to compile.' }
    foreach ($runtime in @($LegacyGameRoot, $game)) {
        $core = Join-Path $runtime 'starsector-core'
        if (!(Test-Path -LiteralPath "$core\starfarer.api.jar")) { throw "Missing API under $core" }
        Write-Host "Testing $Jar against $core"
        foreach ($suite in $suites) {
            & "$runtime\jre\bin\java.exe" -Xverify:all -cp "$stage\tests;$deps;$core\*" $suite
            if ($LASTEXITCODE -ne 0) { throw "$suite failed on $runtime" }
        }
    }
} finally {
    Pop-Location
    Remove-ChiefNavigatorBuildStage -StageRoot $stage -ProjectRoot $root
}
