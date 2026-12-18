# Renders the HTML mockups in this folder to PNG files in ../images, and the
# store icon to the fastlane metadata.
# Needs an already installed Chromium-based browser (Brave, Chrome, Edge);
# pass -Browser <path> or set MOCKUP_BROWSER to choose one explicitly.
param(
    [string]$Browser = $env:MOCKUP_BROWSER,
    [string[]]$Only = @()
)

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$out = Join-Path (Split-Path -Parent $here) 'images'
$store = Join-Path (Split-Path -Parent (Split-Path -Parent $here)) 'fastlane\metadata\android\en-US\images'

if (-not $Browser) {
    $candidates = @(
        "$env:ProgramFiles\BraveSoftware\Brave-Browser\Application\brave.exe",
        "$env:ProgramFiles\Google\Chrome\Application\chrome.exe",
        "${env:ProgramFiles(x86)}\Google\Chrome\Application\chrome.exe",
        "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe",
        "$env:ProgramFiles\Microsoft\Edge\Application\msedge.exe"
    )
    $Browser = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $Browser) { throw 'No Chromium-based browser found. Use -Browser <path>.' }
New-Item -ItemType Directory -Force $out | Out-Null

# Window sizes include the transparent margin around the device frame.
$phone = '484,964'
$shots = @(
    @('dashboard.html',  '',                 'dashboard-light.png',     $phone),
    @('dashboard.html',  '?theme=dark',      'dashboard-dark.png',      $phone),
    @('dashboard.html',  '?sheet=instances', 'instance-switcher.png',   $phone),
    @('room.html',       '',                 'room.png',                $phone),
    @('device.html',     '',                 'device-detail.png',       $phone),
    @('thermostat.html', '',                 'thermostat.png',          $phone),
    @('chart.html',      '',                 'chart.png',               $phone),
    @('chart.html',      '?theme=dark',      'chart-dark.png',          $phone),
    @('events.html',     '',                 'event-monitor.png',       $phone),
    @('setup.html',      '',                 'setup-wizard.png',        $phone),
    @('setup.html',      '?dialog=cert',     'certificate-dialog.png',  $phone),
    @('tablet.html',     '',                 'tablet.png',              '1304,824'),
    @('sliders.html',    '',                 'sliders.png',             '1112,980'),
    @('fhem-config.html', '',                'fhem-config.png',         '1112,1420'),
    # The store icon: 512 x 512 pixels, into the fastlane metadata.
    @('icon.html',       '',                 'icon.png',                '256,256', $store)
)

foreach ($s in $shots) {
    if ($Only.Count -gt 0 -and $Only -notcontains $s[2]) { continue }
    $url = 'file:///' + ((Join-Path $here $s[0]) -replace '\\', '/' -replace ' ', '%20') + $s[1]
    $dir = if ($s.Count -gt 4) { $s[4] } else { $out }
    New-Item -ItemType Directory -Force $dir | Out-Null
    $png = Join-Path $dir $s[2]
    $arguments = @(
        '--headless=new', '--disable-gpu', '--hide-scrollbars',
        '--force-device-scale-factor=2', '--default-background-color=00000000',
        "--window-size=$($s[3])", "--screenshot=`"$png`"", "`"$url`""
    )
    Start-Process -FilePath $Browser -ArgumentList $arguments -Wait -WindowStyle Hidden
    Write-Host "rendered $($s[2])"
}
