Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.IO.Compression.FileSystem

$outputDir = Join-Path $PSScriptRoot "..\google_drive_icons"
if (-not (Test-Path $outputDir)) {
    New-Item -ItemType Directory -Path $outputDir | Out-Null
}

$zipPath = Join-Path $PSScriptRoot "..\easyappicon-icons.zip"
$sourcePath = Join-Path $outputDir "source_icon_1024.png"

# Extract 1024x1024 or 512x512 icon from easyappicon-icons.zip
$zip = [System.IO.Compression.ZipFile]::OpenRead($zipPath)
$entry = $zip.GetEntry("ios/iTunesArtwork@2x.png")
if (-not $entry) {
    $entry = $zip.GetEntry("android/ic_launcher-web.png")
}
[System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $sourcePath, $true)
$zip.Dispose()

Write-Host "Source image extracted to: $sourcePath"

$srcImage = [System.Drawing.Image]::FromFile($sourcePath)

$sizes = @(256, 128, 64, 32, 16)

foreach ($size in $sizes) {
    $destBitmap = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $graphics = [System.Drawing.Graphics]::FromImage($destBitmap)
    $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
    $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $graphics.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
    $graphics.Clear([System.Drawing.Color]::Transparent)

    $rect = New-Object System.Drawing.Rectangle(0, 0, $size, $size)
    $graphics.DrawImage($srcImage, $rect)

    $destPath = Join-Path $outputDir "icon_${size}x${size}.png"
    $destBitmap.Save($destPath, [System.Drawing.Imaging.ImageFormat]::Png)

    $graphics.Dispose()
    $destBitmap.Dispose()
    Write-Host "Generated: $destPath ($size x $size)"
}

$srcImage.Dispose()
Write-Host "All icons generated successfully!"
