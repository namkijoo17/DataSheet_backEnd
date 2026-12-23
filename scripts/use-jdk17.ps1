$ErrorActionPreference = "Stop"

function Get-JavaMajorVersion([string]$javaExe) {
	$previous = $ErrorActionPreference
	$ErrorActionPreference = "Continue"
	$output = & $javaExe -version 2>&1 | Out-String
	$ErrorActionPreference = $previous
	if ($output -match 'version "1\.(\d+)') {
		return [int]$Matches[1]
	}
	if ($output -match 'version "(\d+)') {
		return [int]$Matches[1]
	}
	return 0
}

function Find-JdkHome {
	$homes = New-Object System.Collections.Generic.List[string]

	if ($env:JAVA_HOME) {
		$homes.Add($env:JAVA_HOME)
	}

	$javaCmd = Get-Command java -ErrorAction SilentlyContinue
	if ($javaCmd) {
		$homes.Add((Split-Path (Split-Path $javaCmd.Source -Parent) -Parent))
	}

	$searchRoots = @(
		"C:\Program Files\Java",
		"C:\Program Files\Eclipse Adoptium",
		"C:\Program Files\Microsoft",
		"C:\Program Files\Amazon Corretto",
		"C:\Program Files\Zulu",
		"C:\Program Files\BellSoft",
		"E:\Java",
		"E:\jdk"
	)

	foreach ($root in $searchRoots) {
		if (-not (Test-Path $root)) {
			continue
		}
		Get-ChildItem $root -Directory -ErrorAction SilentlyContinue | ForEach-Object {
			$homes.Add($_.FullName)
		}
	}

	foreach ($jdkDir in ($homes | Select-Object -Unique)) {
		$javaExe = Join-Path $jdkDir "bin\java.exe"
		if (-not (Test-Path $javaExe)) {
			continue
		}
		$major = Get-JavaMajorVersion $javaExe
		if ($major -ge 17) {
			return $jdkDir
		}
	}

	return $null
}

$jdkHome = Find-JdkHome
if (-not $jdkHome) {
	throw "JDK 17 이상을 찾을 수 없습니다. 회사 서버에 JDK 17을 설치하세요. 현재 PATH의 java는 8일 수 있습니다."
}

$javaExe = Join-Path $jdkHome "bin\java.exe"
Write-Host "Using JDK: $jdkHome"
& $javaExe -version

if ($env:GITHUB_ENV) {
	Add-Content -Path $env:GITHUB_ENV -Value "JAVA_HOME=$jdkHome"
	Add-Content -Path $env:GITHUB_ENV -Value "PATH=$jdkHome\bin;$env:PATH"
}
