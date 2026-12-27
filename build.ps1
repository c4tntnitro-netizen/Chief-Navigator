param([switch]$Release)

$ErrorActionPreference = "Stop"

$modRoot = $PSScriptRoot
$starsectorRoot = $modRoot
while ($starsectorRoot -and -not ((Test-Path -LiteralPath (Join-Path $starsectorRoot 'starsector-core/starfarer.api.jar') -PathType Leaf) -and (Test-Path -LiteralPath (Join-Path $starsectorRoot 'jdk-23+7/bin/java.exe') -PathType Leaf))) {
    $starsectorRoot = Split-Path $starsectorRoot -Parent
}
if (-not $starsectorRoot) { throw "Cannot locate Starsector above the source repository." }
$modsRoot = Join-Path $starsectorRoot 'mods'
$coreRoot = Join-Path $starsectorRoot "starsector-core"
$graphicsLibJar = Join-Path $modsRoot "GraphicsLib\jars\Graphics.jar"
$consoleCommandsJar = Join-Path $modsRoot "Console Commands\jars\lw_Console.jar"
$combatChatterJar = Join-Path $modsRoot "Combat Chatter\jars\CombatChatter.jar"
# Combat Chatter's HUD font comes from LazyLib.
$lazyLibJar = Join-Path $modsRoot "LazyLib\jars\LazyLib.jar"
$kotlinRuntime = Join-Path $modsRoot "LazyLib\jars\internal\Kotlin-Runtime.jar"
# Compile the isolated optional-settings bridge; LunaLib is not bundled or required to play.
$lunaLibJar = Join-Path $modsRoot "LunaLib\jars\LunaLib.jar"
$jdkRoot = Join-Path $starsectorRoot "jdk-23+7\bin"
$stagingRoot = Join-Path $modRoot ('out_build_staging\' + [Guid]::NewGuid().ToString('N'))
$outputRoot = Join-Path $stagingRoot 'classes'
$javaTmpRoot = Join-Path $stagingRoot 'java_tmp'
$stagedJarPath = Join-Path $stagingRoot 'ChiefNavigator.jar'
$jarDirectory = Join-Path $modRoot "jars"
. (Join-Path $modRoot 'tools\install_build_jar.ps1')
$modInfoPath = Join-Path $modRoot 'mod_info.json'
$modInfo = [System.IO.File]::ReadAllText($modInfoPath)
$jarPath = Join-Path $jarDirectory (Get-ChiefNavigatorBuildJarName -ModInfo $modInfo -Release:$Release)

$peerlessRoot = Join-Path $modsRoot 'Peerless Skills'
$peerlessCompileJars = @()
$peerlessManifest = Join-Path $peerlessRoot 'mod_info.json'
if (Test-Path -LiteralPath $peerlessManifest -PathType Leaf) {
    $peerlessCompileJars = @((Get-Content -LiteralPath $peerlessManifest -Raw | ConvertFrom-Json).jars |
        ForEach-Object { Join-Path $peerlessRoot $_ })
}

$classpath = (@($peerlessCompileJars) + @(
    (Join-Path $coreRoot "starfarer.api.jar"),
    (Join-Path $coreRoot "json.jar"),
    (Join-Path $coreRoot "lwjgl.jar"),
    (Join-Path $coreRoot "lwjgl_util.jar"),
    (Join-Path $coreRoot "log4j-1.2.9.jar"),
    $graphicsLibJar,
    $consoleCommandsJar,
    $combatChatterJar,
    $lazyLibJar,
    $kotlinRuntime,
    $lunaLibJar
)) -join ";"

function Assert-RulesCsv {
    param([string]$Path)

    # Import-Csv tolerates malformed closing quotes that Starsector rejects.
    # Validate with the installed game loader before any compilation/packaging.
    $nativeCsvClasspath = @(
        (Join-Path $coreRoot "starfarer_obf.jar"),
        (Join-Path $coreRoot "fs.common_obf.jar"),
        (Join-Path $coreRoot "json.jar")
    ) -join ";"
    & (Join-Path $jdkRoot "java.exe") "-Djava.io.tmpdir=$javaTmpRoot" --source 17 -cp $nativeCsvClasspath `
        (Join-Path $modRoot "tools\RulesCsvValidation.java") $Path
    if ($LASTEXITCODE -ne 0) {
        throw "Starsector's native rules.csv validation failed."
    }

    $rows = @(Import-Csv -LiteralPath $Path)
    if ($rows.Count -eq 0) {
        throw "rules.csv contains no rule rows: $Path"
    }

    $ruleIds = [System.Collections.Generic.HashSet[string]]::new(
        [System.StringComparer]::OrdinalIgnoreCase)
    foreach ($row in $rows) {
        if ([string]::IsNullOrWhiteSpace($row.id)) {
            throw "rules.csv contains a row with no rule id."
        }
        if (-not $ruleIds.Add($row.id)) {
            throw "rules.csv contains duplicate rule id '$($row.id)'."
        }
        if ([string]::IsNullOrWhiteSpace($row.options)) {
            continue
        }

        $optionIds = [System.Collections.Generic.HashSet[string]]::new(
            [System.StringComparer]::OrdinalIgnoreCase)
        foreach ($line in ($row.options -split "`r?`n")) {
            if ([string]::IsNullOrWhiteSpace($line)) {
                continue
            }
            if ($line -notmatch '^\s*\d+:([^:]+):(.*)$') {
                throw "rules.csv rule '$($row.id)' has malformed option '$line'."
            }
            $optionId = $Matches[1].Trim()
            if (-not $optionIds.Add($optionId)) {
                throw "rules.csv rule '$($row.id)' repeats option id '$optionId'."
            }
            $optionLabel = $Matches[2].Trim()
            $punctuationProbe = $optionLabel -replace '\s+\([^()]*\)$', ''
            # Interrupted spoken choices may end with an em dash and closing quote.
            if ($punctuationProbe -notmatch '(?:[.?!](?:"|”)?|—(?:"|”))$') {
                throw "rules.csv rule '$($row.id)' has an option without terminal punctuation: '$optionLabel'."
            }
        }
    }
}

function Assert-RuleCommandRegistration {
    param(
        [string[]]$RegisteredPackages,
        [string[]]$CommandSources,
        [string]$CompiledRoot = "")

    if (-not $CommandSources) {
        throw "No Chief Navigator rule-command sources found."
    }
    $commandNames = [System.Collections.Generic.HashSet[string]]::new(
        [System.StringComparer]::Ordinal)
    foreach ($source in $CommandSources) {
        $commandName = [System.IO.Path]::GetFileNameWithoutExtension($source)
        if (-not $commandNames.Add($commandName)) {
            throw "Rule-command name '$commandName' is ambiguous across source packages."
        }
        $packageMatch = [regex]::Match(
            [System.IO.File]::ReadAllText($source),
            '(?m)^\s*package\s+([\w.]+)\s*;')
        if (-not $packageMatch.Success) {
            throw "Rule command '$commandName' has no package declaration."
        }
        $packageName = $packageMatch.Groups[1].Value
        if ($RegisteredPackages -cnotcontains $packageName) {
            throw "Rule command '$commandName' requires '$packageName' in settings.json ruleCommandPackages."
        }
        if (-not [string]::IsNullOrWhiteSpace($CompiledRoot)) {
            $classPath = Join-Path $CompiledRoot (
                $packageName.Replace('.', '/') + '/' + $commandName + '.class')
            if (-not (Test-Path -LiteralPath $classPath -PathType Leaf)) {
                throw "Compiled rule command '$commandName' is missing: $classPath"
            }
        }
    }
}

try {
    New-Item -ItemType Directory -Force -Path $outputRoot, $javaTmpRoot, $jarDirectory | Out-Null
    Assert-RulesCsv (Join-Path $modRoot "data\campaign\rules.csv")

    # Compile only the constructor bridge against the two API signatures. All
    # other code, including the subclasses, sees the real installed game API.
    $bridge = Join-Path $modRoot 'src\chiefnavigator\compat\ThreatConstruction.java'
    $bridgeOutput = Join-Path $stagingRoot 'threat-bridge'
    & (Join-Path $jdkRoot "javac.exe") "-J-Djava.io.tmpdir=$javaTmpRoot" -encoding UTF-8 --release 17 -cp $classpath `
        -d $bridgeOutput (Join-Path $modRoot 'tools\threat-api\ThreatShipConstructionScript.java') $bridge
    if ($LASTEXITCODE -ne 0) { throw 'Threat construction bridge compilation failed.' }
    Copy-Item -LiteralPath (Join-Path $bridgeOutput 'chiefnavigator') -Destination $outputRoot -Recurse

    $sources = Get-ChildItem -LiteralPath (Join-Path $modRoot "src") -Recurse -Filter "*.java" |
        Where-Object { $_.FullName -ne $bridge } |
        Select-Object -ExpandProperty FullName

    if (-not $sources) {
        throw "No Java sources found."
    }

    $settings = Get-Content -LiteralPath (Join-Path $modRoot "data\config\settings.json") -Raw |
        ConvertFrom-Json
    $commandSources = @($sources | Where-Object {
        [System.IO.Path]::GetFileName($_) -match '^ChiefNavigator.*CMD\.java$'
    })
    Assert-RuleCommandRegistration -RegisteredPackages $settings.ruleCommandPackages `
        -CommandSources $commandSources

    $resolvedOutput = (Resolve-Path -LiteralPath $outputRoot).Path
    $resolvedProject = (Resolve-Path -LiteralPath $modRoot).Path
    if (-not $resolvedOutput.StartsWith($resolvedProject + '\', [StringComparison]::OrdinalIgnoreCase)) {
        throw "Build output must remain inside the source repository."
    }
    $sourceList = Join-Path $stagingRoot 'sources.args'
    [IO.File]::WriteAllLines($sourceList, @($sources | ForEach-Object { '"' + $_.Replace('\', '/') + '"' }), [Text.UTF8Encoding]::new($false))
    # All project sources are explicit. Ignore .java files bundled inside dependency JARs.
    & (Join-Path $jdkRoot "javac.exe") "-J-Djava.io.tmpdir=$javaTmpRoot" -encoding UTF-8 --release 17 -sourcepath $javaTmpRoot -cp "$outputRoot;$classpath" -d $outputRoot "@$sourceList"
    if ($LASTEXITCODE -ne 0) {
        throw "javac failed with exit code $LASTEXITCODE"
    }

    Assert-RuleCommandRegistration -RegisteredPackages $settings.ruleCommandPackages `
        -CommandSources $commandSources -CompiledRoot $outputRoot

    & (Join-Path $jdkRoot "jar.exe") "-J-Djava.io.tmpdir=$javaTmpRoot" --create --file $stagedJarPath -C $outputRoot .
    if ($LASTEXITCODE -ne 0) {
        throw "jar failed with exit code $LASTEXITCODE"
    }

    Install-ChiefNavigatorBuildJar -StagedJarPath $stagedJarPath -DestinationPath $jarPath `
        -ModInfoPath $modInfoPath -ExpectedModInfo $modInfo

} finally {
    Remove-ChiefNavigatorBuildStage -StageRoot $stagingRoot -ProjectRoot $modRoot
}
Write-Host "BUILD OK -> $jarPath"
