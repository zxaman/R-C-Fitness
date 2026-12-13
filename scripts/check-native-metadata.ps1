[CmdletBinding()]
param(
    [string]$OutputDirectory,
    [ValidateRange(5, 300)]
    [int]$TimeoutSeconds = 30
)

$ErrorActionPreference = 'Stop'

$ProjectRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($OutputDirectory)) {
    $OutputDirectory = Join-Path $ProjectRoot 'investigation/native-metadata'
}
elseif (-not [System.IO.Path]::IsPathRooted($OutputDirectory)) {
    $OutputDirectory = Join-Path $ProjectRoot $OutputDirectory
}

$OutputDirectory = [System.IO.Path]::GetFullPath($OutputDirectory)
$RunStartedUtc = [DateTime]::UtcNow
$RunId = $RunStartedUtc.ToString("yyyyMMdd'T'HHmmssfff'Z'", [System.Globalization.CultureInfo]::InvariantCulture)
$RunDirectory = Join-Path $OutputDirectory ("run-{0}" -f $RunId)
$ReportPath = Join-Path $OutputDirectory 'RETRIEVAL-REPORT.md'
$RunLogPath = Join-Path $RunDirectory 'RETRIEVAL-LOG.md'
$ZipPath = Join-Path $OutputDirectory 'native-metadata-results.zip'

$MavenCentralBase = 'https://repo.maven.apache.org/maven2'
$GoogleMavenBase = 'https://dl.google.com/dl/android/maven2'
$script:Records = [System.Collections.Generic.List[object]]::new()
$script:HttpClient = $null
$script:RunDirectory = $RunDirectory
$script:OutputDirectory = $OutputDirectory
$script:ReportPath = $ReportPath
$script:RunLogPath = $RunLogPath
$script:ZipPath = $ZipPath
$script:TimeoutSeconds = $TimeoutSeconds

New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
New-Item -ItemType Directory -Path $RunDirectory -Force | Out-Null

function Get-RootErrorMessage {
    param([System.Exception]$Exception)

    if ($null -eq $Exception) {
        return 'Unknown error.'
    }

    $message = $Exception.GetBaseException().Message
    $message = $message -replace '[\r\n]+', ' '
    return $message
}

function ConvertTo-MarkdownCell {
    param([AllowNull()][object]$Value)

    if ($null -eq $Value) {
        return ''
    }

    $text = [string]$Value
    $text = $text.Replace('|', '\|')
    return ($text -replace '[\r\n]+', ' ')
}

function Add-ReportRecord {
    param(
        [string]$StartedAtUtc,
        [string]$CompletedAtUtc,
        [string]$Stage,
        [string]$Artifact,
        [string]$Version,
        [string]$SourceUrl,
        [string]$HttpStatusCode,
        [string]$HttpStatusText,
        [string]$Result,
        [long]$ResponseBytes,
        [string]$SavedResponse,
        [string]$Details
    )

    $script:Records.Add([pscustomobject]@{
        StartedAtUtc   = $StartedAtUtc
        CompletedAtUtc = $CompletedAtUtc
        Stage          = $Stage
        Artifact       = $Artifact
        Version        = $Version
        SourceUrl      = $SourceUrl
        HttpStatusCode = $HttpStatusCode
        HttpStatusText = $HttpStatusText
        Result         = $Result
        ResponseBytes  = $ResponseBytes
        SavedResponse  = $SavedResponse
        Details        = $Details
    })
}

function Invoke-MetadataDownload {
    param(
        [string]$Stage,
        [string]$Artifact,
        [string]$Version,
        [string]$SourceUrl,
        [string]$DestinationPath
    )

    $startedAtUtc = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
    $completedAtUtc = ''
    $httpStatusCode = ''
    $httpStatusText = ''
    $result = 'Request failed'
    $responseBytes = [long]0
    $savedResponse = ''
    $details = ''
    $response = $null

    try {
        $response = $script:HttpClient.GetAsync($SourceUrl).GetAwaiter().GetResult()
        $httpStatusCode = [string][int]$response.StatusCode
        $httpStatusText = [string]$response.ReasonPhrase
        $bytes = [byte[]]$response.Content.ReadAsByteArrayAsync().GetAwaiter().GetResult()
        if ($null -eq $bytes) {
            $bytes = [byte[]]@()
        }
        $responseBytes = $bytes.Length

        if ([int]$httpStatusCode -ge 200 -and [int]$httpStatusCode -lt 300) {
            $result = 'Retrieved'
            $savePath = $DestinationPath
        }
        else {
            $result = 'HTTP failure'
            $savePath = '{0}.http-{1}.body' -f $DestinationPath, $httpStatusCode
            $details = 'HTTP {0} {1}' -f $httpStatusCode, $httpStatusText
        }

        $parentDirectory = Split-Path -Parent $savePath
        New-Item -ItemType Directory -Path $parentDirectory -Force | Out-Null
        [System.IO.File]::WriteAllBytes($savePath, $bytes)
        $savedResponse = Get-RunRelativePath -Path ([System.IO.Path]::GetFullPath($savePath))
    }
    catch {
        $result = 'Request/save failure'
        $details = Get-RootErrorMessage -Exception $_.Exception
    }
    finally {
        if ($null -ne $response) {
            $response.Dispose()
        }
        $completedAtUtc = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
    }

    Add-ReportRecord `
        -StartedAtUtc $startedAtUtc `
        -CompletedAtUtc $completedAtUtc `
        -Stage $Stage `
        -Artifact $Artifact `
        -Version $Version `
        -SourceUrl $SourceUrl `
        -HttpStatusCode $httpStatusCode `
        -HttpStatusText $httpStatusText `
        -Result $result `
        -ResponseBytes $responseBytes `
        -SavedResponse $savedResponse `
        -Details $details

    if ($result -eq 'Retrieved') {
        Write-Host ('OK   {0} {1} [{2}]' -f $Artifact, $Version, $httpStatusCode)
    }
    else {
        Write-Warning ('FAIL {0} {1}: {2}' -f $Artifact, $Version, $details)
    }

    return [pscustomobject]@{
        Success        = ($result -eq 'Retrieved')
        StatusCode     = $httpStatusCode
        StatusText     = $httpStatusText
        SavedResponse  = $savedResponse
        SourceUrl      = $SourceUrl
        Artifact       = $Artifact
        Version        = $Version
        Result         = $result
    }
}

function Get-ReportPathLabel {
    param([string]$Path)

    $projectPrefix = $ProjectRoot + [System.IO.Path]::DirectorySeparatorChar
    if ($Path.StartsWith($projectPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        return ($Path.Substring($projectPrefix.Length).Replace('\', '/'))
    }

    return ('<custom output directory>/{0}' -f [System.IO.Path]::GetFileName($Path))
}

function Get-RunRelativePath {
    param([string]$Path)

    $runPrefix = $script:RunDirectory + [System.IO.Path]::DirectorySeparatorChar
    if ($Path.StartsWith($runPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        return ($Path.Substring($runPrefix.Length).Replace('\', '/'))
    }

    return [System.IO.Path]::GetFileName($Path)
}

function Get-ArtifactMetadataUrl {
    param([pscustomobject]$Spec)

    return ('{0}/{1}/{2}/maven-metadata.xml' -f $Spec.BaseUrl.TrimEnd('/'), $Spec.GroupPath, $Spec.ArtifactId)
}

function Get-ArtifactMetadataPath {
    param([pscustomobject]$Spec)

    $relativePath = Join-Path $Spec.RepositoryFolder (Join-Path $Spec.GroupPath (Join-Path $Spec.ArtifactId 'maven-metadata.xml'))
    return (Join-Path $script:RunDirectory $relativePath)
}

function Get-ArtifactPomUrl {
    param(
        [pscustomobject]$Spec,
        [string]$Version
    )

    return ('{0}/{1}/{2}/{3}/{2}-{3}.pom' -f $Spec.BaseUrl.TrimEnd('/'), $Spec.GroupPath, $Spec.ArtifactId, $Version)
}

function Get-ArtifactPomPath {
    param(
        [pscustomobject]$Spec,
        [string]$Version
    )

    $pomFileName = '{0}-{1}.pom' -f $Spec.ArtifactId, $Version
    $relativePath = Join-Path $Spec.RepositoryFolder (Join-Path $Spec.GroupPath (Join-Path $Spec.ArtifactId (Join-Path $Version $pomFileName)))
    return (Join-Path $script:RunDirectory $relativePath)
}

function Invoke-ArtifactPomDownload {
    param(
        [pscustomobject]$Spec,
        [string]$Version
    )

    $pomUrl = Get-ArtifactPomUrl -Spec $Spec -Version $Version
    $pomPath = Get-ArtifactPomPath -Spec $Spec -Version $Version
    return Invoke-MetadataDownload `
        -Stage 'POM' `
        -Artifact ('{0}:{1}' -f $Spec.GroupId, $Spec.ArtifactId) `
        -Version $Version `
        -SourceUrl $pomUrl `
        -DestinationPath $pomPath
}

function Read-MavenVersions {
    param(
        [string]$MetadataPath,
        [string]$Artifact,
        [string]$MetadataUrl
    )

    try {
        $xml = New-Object System.Xml.XmlDocument
        $xml.XmlResolver = $null
        $xml.Load($MetadataPath)
        $nodes = $xml.SelectNodes("//*[local-name()='version']")
        $versions = @(
            foreach ($node in $nodes) {
                $value = $node.InnerText.Trim()
                if (-not [string]::IsNullOrWhiteSpace($value)) {
                    $value
                }
            }
        )

        if ($versions.Count -eq 0) {
            $now = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
            Add-ReportRecord `
                -StartedAtUtc $now `
                -CompletedAtUtc $now `
                -Stage 'Metadata parse' `
                -Artifact $Artifact `
                -Version '' `
                -SourceUrl $MetadataUrl `
                -HttpStatusCode '' `
                -HttpStatusText '' `
                -Result 'No versions found' `
                -ResponseBytes 0 `
                -SavedResponse (Get-RunRelativePath -Path $MetadataPath) `
                -Details 'The metadata XML contained no <version> entries.'
            return @()
        }

        return @($versions | Sort-Object -Unique)
    }
    catch {
        $now = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
        Add-ReportRecord `
            -StartedAtUtc $now `
            -CompletedAtUtc $now `
            -Stage 'Metadata parse' `
            -Artifact $Artifact `
            -Version '' `
            -SourceUrl $MetadataUrl `
            -HttpStatusCode '' `
            -HttpStatusText '' `
            -Result 'Parse failure' `
            -ResponseBytes 0 `
            -SavedResponse (Get-RunRelativePath -Path $MetadataPath) `
            -Details (Get-RootErrorMessage -Exception $_.Exception)
        Write-Warning ('Could not parse metadata for {0}.' -f $Artifact)
        return @()
    }
}

function Get-LatestStableNumericVersion {
    param(
        [string[]]$Versions,
        [string]$Pattern
    )

    $candidates = @(
        foreach ($versionText in $Versions) {
            if ($versionText -match $Pattern) {
                try {
                    [pscustomobject]@{
                        Text    = $versionText
                        Parsed  = [version]$versionText
                    }
                }
                catch {
                    # Ignore versions that match the shape but cannot be parsed numerically.
                }
            }
        }
    )

    if ($candidates.Count -eq 0) {
        return $null
    }

    $latest = $candidates |
        Sort-Object -Property @{ Expression = { $_.Parsed }; Descending = $true } |
        Select-Object -First 1
    return [string]$latest.Text
}

function Add-VersionSelectionFailure {
    param(
        [string]$Artifact,
        [string]$SourceUrl,
        [string]$Details
    )

    $now = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
    Add-ReportRecord `
        -StartedAtUtc $now `
        -CompletedAtUtc $now `
        -Stage 'Stable-version selection' `
        -Artifact $Artifact `
        -Version '' `
        -SourceUrl $SourceUrl `
        -HttpStatusCode '' `
        -HttpStatusText '' `
        -Result 'Not selected' `
        -ResponseBytes 0 `
        -SavedResponse '' `
        -Details $Details
    Write-Warning ('No stable version selected for {0}: {1}' -f $Artifact, $Details)
}

function Write-RetrievalReport {
    $finishedAtUtc = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
    $records = @($script:Records.ToArray())
    $retrieved = @($records | Where-Object { $_.Result -eq 'Retrieved' })
    $notRetrieved = @($records | Where-Object { $_.Result -ne 'Retrieved' })
    $lines = [System.Collections.Generic.List[string]]::new()

    $lines.Add('# Native Maven Metadata Retrieval Report')
    $lines.Add('')
    $lines.Add(('- Run started (UTC): `{0}`' -f $RunStartedUtc.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)))
    $lines.Add(('- Run completed (UTC): `{0}`' -f $finishedAtUtc))
    $lines.Add(('- Timeout per request: `{0}` seconds' -f $script:TimeoutSeconds))
    $lines.Add(('- Output directory: `{0}`' -f (Get-ReportPathLabel -Path $script:OutputDirectory)))
    $lines.Add(('- Raw-response run directory: `{0}`' -f (Get-ReportPathLabel -Path $script:RunDirectory)))
    $lines.Add(('- Run retrieval log: `{0}`' -f (Get-ReportPathLabel -Path $script:RunLogPath)))
    $lines.Add(('- ZIP output: `{0}`' -f (Get-ReportPathLabel -Path $script:ZipPath)))
    $lines.Add(('- HTTP 2xx responses saved: **{0}**' -f $retrieved.Count))
    $lines.Add(('- Failed, unparseable or unselected items: **{0}**' -f $notRetrieved.Count))
    $lines.Add('')
    $lines.Add('The script does not install dependencies or alter project configuration. HTTP error bodies are saved beside their expected response with an `.http-<status>.body` suffix. A network failure with no HTTP response is recorded without inventing a status code.')
    $lines.Add('')
    $lines.Add('| Started (UTC) | Completed (UTC) | Stage | Artifact | Version | HTTP status | Result | Bytes | Source URL | Saved response | Details |')
    $lines.Add('|---|---|---|---|---|---:|---|---:|---|---|---|')

    foreach ($record in $records) {
        $httpStatus = ''
        if (-not [string]::IsNullOrWhiteSpace($record.HttpStatusCode)) {
            $httpStatus = $record.HttpStatusCode
            if (-not [string]::IsNullOrWhiteSpace($record.HttpStatusText)) {
                $httpStatus = '{0} {1}' -f $record.HttpStatusCode, $record.HttpStatusText
            }
        }

        $cells = @(
            $record.StartedAtUtc,
            $record.CompletedAtUtc,
            $record.Stage,
            $record.Artifact,
            $record.Version,
            $httpStatus,
            $record.Result,
            [string]$record.ResponseBytes,
            $record.SourceUrl,
            $record.SavedResponse,
            $record.Details
        ) | ForEach-Object { ConvertTo-MarkdownCell $_ }
        $lines.Add(('| {0} |' -f ($cells -join ' | ')))
    }

    $lines.Add('')
    $lines.Add('## Interpretation')
    $lines.Add('')
    $lines.Add('- `Retrieved` means an HTTP 2xx response was saved. It does **not** certify that the artifact is compatible with the project.')
    $lines.Add('- `HTTP failure` includes the actual HTTP code and saves the raw error body when the server provided one.')
    $lines.Add('- `Request/save failure`, `Parse failure`, `No versions found`, and `Not selected` identify network, local write, metadata parsing, missing-version, or stable-version-selection issues.')
    $lines.Add('- Room selection is the highest numeric stable 2.x version common to both `room-runtime` and `room-compiler` metadata. Prerelease labels are excluded. Location selection is the highest numeric non-prerelease version found in its metadata.')
    $lines.Add('- Review the saved POMs and the Kotlin/KSP/AGP/Gradle compatibility sources together before recommending or adding any dependency.')

    $encoding = [System.Text.UTF8Encoding]::new($false)
    $reportText = $lines -join [Environment]::NewLine
    [System.IO.File]::WriteAllText($script:ReportPath, $reportText, $encoding)
    [System.IO.File]::WriteAllText($script:RunLogPath, $reportText, $encoding)
}

function New-MetadataResultsArchive {
    Add-Type -AssemblyName System.IO.Compression -ErrorAction Stop
    Add-Type -AssemblyName System.IO.Compression.FileSystem -ErrorAction Stop

    if ([System.IO.File]::Exists($script:ZipPath)) {
        [System.IO.File]::Delete($script:ZipPath)
    }

    $archive = $null
    try {
        $archive = [System.IO.Compression.ZipFile]::Open(
            $script:ZipPath,
            [System.IO.Compression.ZipArchiveMode]::Create
        )

        [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $archive,
            $script:ReportPath,
            'RETRIEVAL-REPORT.md',
            [System.IO.Compression.CompressionLevel]::Optimal
        )

        $runFolderName = [System.IO.Path]::GetFileName($script:RunDirectory)
        $runPrefix = $script:RunDirectory + [System.IO.Path]::DirectorySeparatorChar
        $runFiles = @(Get-ChildItem -LiteralPath $script:RunDirectory -File -Recurse -Force)
        foreach ($file in $runFiles) {
            $relativePath = $file.FullName.Substring($runPrefix.Length).Replace('\', '/')
            $entryName = '{0}/{1}' -f $runFolderName, $relativePath
            [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $archive,
                $file.FullName,
                $entryName,
                [System.IO.Compression.CompressionLevel]::Optimal
            )
        }
    }
    finally {
        if ($null -ne $archive) {
            $archive.Dispose()
        }
    }
}

$ArtifactSpecs = @(
    [pscustomobject]@{
        Key              = 'kgp'
        GroupId          = 'org.jetbrains.kotlin'
        GroupPath        = 'org/jetbrains/kotlin'
        ArtifactId       = 'kotlin-gradle-plugin'
        RepositoryFolder = 'maven-central'
        BaseUrl          = $MavenCentralBase
        FixedVersion     = '2.5.0'
    },
    [pscustomobject]@{
        Key              = 'kotlin-compiler-embeddable'
        GroupId          = 'org.jetbrains.kotlin'
        GroupPath        = 'org/jetbrains/kotlin'
        ArtifactId       = 'kotlin-compiler-embeddable'
        RepositoryFolder = 'maven-central'
        BaseUrl          = $MavenCentralBase
        FixedVersion     = '2.5.0'
    },
    [pscustomobject]@{
        Key              = 'ksp'
        GroupId          = 'com.google.devtools.ksp'
        GroupPath        = 'com/google/devtools/ksp'
        ArtifactId       = 'symbol-processing-gradle-plugin'
        RepositoryFolder = 'maven-central'
        BaseUrl          = $MavenCentralBase
        FixedVersion     = '2.3.15'
    },
    [pscustomobject]@{
        Key              = 'room-runtime'
        GroupId          = 'androidx.room'
        GroupPath        = 'androidx/room'
        ArtifactId       = 'room-runtime'
        RepositoryFolder = 'google-maven'
        BaseUrl          = $GoogleMavenBase
        FixedVersion     = ''
    },
    [pscustomobject]@{
        Key              = 'room-compiler'
        GroupId          = 'androidx.room'
        GroupPath        = 'androidx/room'
        ArtifactId       = 'room-compiler'
        RepositoryFolder = 'google-maven'
        BaseUrl          = $GoogleMavenBase
        FixedVersion     = ''
    },
    [pscustomobject]@{
        Key              = 'play-services-location'
        GroupId          = 'com.google.android.gms'
        GroupPath        = 'com/google/android/gms'
        ArtifactId       = 'play-services-location'
        RepositoryFolder = 'google-maven'
        BaseUrl          = $GoogleMavenBase
        FixedVersion     = ''
    }
)

$MetadataResults = @{}

try {
    # Add TLS 1.2 for this PowerShell process (important for Windows PowerShell/.NET Framework).
    [System.Net.ServicePointManager]::SecurityProtocol = [System.Net.ServicePointManager]::SecurityProtocol -bor [System.Net.SecurityProtocolType]::Tls12
    Add-Type -AssemblyName System.Net.Http -ErrorAction Stop
    $script:HttpClient = [System.Net.Http.HttpClient]::new()
    $script:HttpClient.Timeout = [TimeSpan]::FromSeconds($TimeoutSeconds)
    $script:HttpClient.DefaultRequestHeaders.UserAgent.ParseAdd('R-C-Fitness-Native-Metadata-Check/1.0')
    $script:HttpClient.DefaultRequestHeaders.Accept.ParseAdd('application/xml')

    foreach ($spec in $ArtifactSpecs) {
        $metadataUrl = Get-ArtifactMetadataUrl -Spec $spec
        $metadataPath = Get-ArtifactMetadataPath -Spec $spec
        $artifactName = '{0}:{1}' -f $spec.GroupId, $spec.ArtifactId
        $fetchResult = Invoke-MetadataDownload `
            -Stage 'Metadata' `
            -Artifact $artifactName `
            -Version '' `
            -SourceUrl $metadataUrl `
            -DestinationPath $metadataPath
        $MetadataResults[$spec.Key] = [pscustomobject]@{
            Spec    = $spec
            Url     = $metadataUrl
            Path    = $metadataPath
            Result  = $fetchResult
        }
    }

    # Fetch the fixed investigation candidates even if an index was unavailable.
    foreach ($spec in $ArtifactSpecs) {
        if (-not [string]::IsNullOrWhiteSpace($spec.FixedVersion)) {
            Invoke-ArtifactPomDownload -Spec $spec -Version $spec.FixedVersion | Out-Null
        }
    }

    $roomRuntimeIndex = $MetadataResults['room-runtime']
    $roomCompilerIndex = $MetadataResults['room-compiler']
    if ($roomRuntimeIndex.Result.Success -and $roomCompilerIndex.Result.Success) {
        $roomRuntimeVersions = @(Read-MavenVersions -MetadataPath $roomRuntimeIndex.Path -Artifact 'androidx.room:room-runtime' -MetadataUrl $roomRuntimeIndex.Url)
        $roomCompilerVersions = @(Read-MavenVersions -MetadataPath $roomCompilerIndex.Path -Artifact 'androidx.room:room-compiler' -MetadataUrl $roomCompilerIndex.Url)
        $commonStableRoomVersions = @(
            $roomRuntimeVersions | Where-Object {
                ($_ -match '^2\.\d+\.\d+(?:\.\d+)?$') -and ($roomCompilerVersions -contains $_)
            } | Select-Object -Unique
        )
        $roomVersion = Get-LatestStableNumericVersion -Versions $commonStableRoomVersions -Pattern '^2\.\d+\.\d+(?:\.\d+)?$'

        if ($roomVersion) {
            Invoke-ArtifactPomDownload -Spec $roomRuntimeIndex.Spec -Version $roomVersion | Out-Null
            Invoke-ArtifactPomDownload -Spec $roomCompilerIndex.Spec -Version $roomVersion | Out-Null
        }
        else {
            Add-VersionSelectionFailure `
                -Artifact 'androidx.room:room-runtime + androidx.room:room-compiler' `
                -SourceUrl ('{0} ; {1}' -f $roomRuntimeIndex.Url, $roomCompilerIndex.Url) `
                -Details 'No common stable numeric Room 2.x version was found in both metadata indexes.'
        }
    }
    else {
        Add-VersionSelectionFailure `
            -Artifact 'androidx.room:room-runtime + androidx.room:room-compiler' `
            -SourceUrl ('{0} ; {1}' -f $roomRuntimeIndex.Url, $roomCompilerIndex.Url) `
            -Details 'One or both Room metadata indexes were unavailable; no Room 2.x version was selected.'
    }

    $locationIndex = $MetadataResults['play-services-location']
    if ($locationIndex.Result.Success) {
        $locationVersions = @(Read-MavenVersions -MetadataPath $locationIndex.Path -Artifact 'com.google.android.gms:play-services-location' -MetadataUrl $locationIndex.Url)
        $locationVersion = Get-LatestStableNumericVersion -Versions $locationVersions -Pattern '^\d+\.\d+\.\d+(?:\.\d+)?$'

        if ($locationVersion) {
            Invoke-ArtifactPomDownload -Spec $locationIndex.Spec -Version $locationVersion | Out-Null
        }
        else {
            Add-VersionSelectionFailure `
                -Artifact 'com.google.android.gms:play-services-location' `
                -SourceUrl $locationIndex.Url `
                -Details 'No stable numeric version was found in the metadata index.'
        }
    }
    else {
        Add-VersionSelectionFailure `
            -Artifact 'com.google.android.gms:play-services-location' `
            -SourceUrl $locationIndex.Url `
            -Details 'The version metadata index was unavailable; no Location version was selected.'
    }
}
catch {
    $now = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
    Add-ReportRecord `
        -StartedAtUtc $now `
        -CompletedAtUtc $now `
        -Stage 'Script setup/flow' `
        -Artifact '' `
        -Version '' `
        -SourceUrl '' `
        -HttpStatusCode '' `
        -HttpStatusText '' `
        -Result 'Script error' `
        -ResponseBytes 0 `
        -SavedResponse '' `
        -Details (Get-RootErrorMessage -Exception $_.Exception)
    Write-Warning 'The investigation encountered a script-level error; completed request records will still be written to the report.'
}
finally {
    if ($null -ne $script:HttpClient) {
        $script:HttpClient.Dispose()
    }
}

Write-RetrievalReport

try {
    New-MetadataResultsArchive
    Write-Host ('ZIP: {0}' -f $ZipPath)
}
catch {
    $archiveError = Get-RootErrorMessage -Exception $_.Exception
    $now = [DateTime]::UtcNow.ToString('o', [System.Globalization.CultureInfo]::InvariantCulture)
    Add-ReportRecord `
        -StartedAtUtc $now `
        -CompletedAtUtc $now `
        -Stage 'Archive' `
        -Artifact 'native-metadata-results.zip' `
        -Version '' `
        -SourceUrl '' `
        -HttpStatusCode '' `
        -HttpStatusText '' `
        -Result 'Archive failure' `
        -ResponseBytes 0 `
        -SavedResponse '' `
        -Details $archiveError
    Write-Warning ('Could not create the results ZIP: {0}' -f $archiveError)

    try {
        if ([System.IO.File]::Exists($script:ZipPath)) {
            [System.IO.File]::Delete($script:ZipPath)
        }
    }
    catch {
        Write-Warning ('Could not remove a partial ZIP archive: {0}' -f (Get-RootErrorMessage -Exception $_.Exception))
    }

    try {
        Write-RetrievalReport
    }
    catch {
        Write-Warning ('Could not update the retrieval report after the ZIP failure: {0}' -f (Get-RootErrorMessage -Exception $_.Exception))
    }
}

$finalRecords = @($script:Records.ToArray())
$retrievedCount = @($finalRecords | Where-Object { $_.Result -eq 'Retrieved' }).Count
$issueCount = @($finalRecords | Where-Object { $_.Result -ne 'Retrieved' }).Count
Write-Host ''
Write-Host ('Retrieval complete: {0} response(s) saved; {1} failure/selection record(s).' -f $retrievedCount, $issueCount)
Write-Host ('Report: {0}' -f $ReportPath)
Write-Host ('Run log: {0}' -f $RunLogPath)
Write-Host ('Raw responses: {0}' -f $RunDirectory)
