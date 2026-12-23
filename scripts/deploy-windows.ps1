$ErrorActionPreference = "Stop"

$projectDir = "E:\DataSheet_Project\DataSheet_backEnd"
$deployDir = "E:\DataSheet_Project\deploy"
$configFile = "E:\DataSheet_Project\config\application.properties"
$jarSource = Join-Path $PSScriptRoot "..\build\libs\DataSheet-0.0.1-SNAPSHOT.jar"
$jarTarget = Join-Path $deployDir "DataSheet.jar"
$logFile = Join-Path $deployDir "app.log"
$errorLogFile = Join-Path $deployDir "app-error.log"
$port = 8080

function Resolve-JavaPath {
	$javaCmd = Get-Command java -ErrorAction SilentlyContinue
	if ($javaCmd) {
		return $javaCmd.Source
	}
	if ($env:JAVA_HOME) {
		$candidate = Join-Path $env:JAVA_HOME "bin\java.exe"
		if (Test-Path $candidate) {
			return $candidate
		}
	}
	$found = Get-ChildItem "C:\Program Files\Java","C:\Program Files\Eclipse Adoptium","C:\Program Files\Microsoft" -Filter java.exe -Recurse -ErrorAction SilentlyContinue |
		Select-Object -First 1 -ExpandProperty FullName
	if ($found) {
		return $found
	}
	throw "java.exe를 찾을 수 없습니다. 회사 서버에 JDK 17을 설치하고 PATH에 추가하세요."
}

if (-not (Test-Path $jarSource)) {
	throw "빌드된 jar를 찾을 수 없습니다: $jarSource"
}
if (-not (Test-Path $configFile)) {
	throw "회사 설정 파일이 없습니다: $configFile"
}

New-Item -ItemType Directory -Force -Path $deployDir | Out-Null

$listeners = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
foreach ($listener in $listeners) {
	$processId = $listener.OwningProcess
	if ($processId -and $processId -ne 0) {
		Write-Host "포트 $port 프로세스 종료: $processId"
		Stop-Process -Id $processId -Force -ErrorAction SilentlyContinue
	}
}

Start-Sleep -Seconds 2
Copy-Item $jarSource $jarTarget -Force

$javaPath = Resolve-JavaPath
$configUri = "file:$($configFile.Replace('\', '/'))"
$workingDir = if (Test-Path $projectDir) { $projectDir } else { $deployDir }

Write-Host "Java: $javaPath"
Write-Host "설정: $configFile"
Write-Host "작업 폴더: $workingDir"

Start-Process -FilePath $javaPath `
	-ArgumentList @("-jar", $jarTarget, "--spring.config.additional-location=$configUri") `
	-WorkingDirectory $workingDir `
	-RedirectStandardOutput $logFile `
	-RedirectStandardError $errorLogFile `
	-WindowStyle Hidden

$ready = $false
for ($i = 0; $i -lt 30; $i++) {
	Start-Sleep -Seconds 2
	try {
		$response = Invoke-WebRequest -Uri "http://127.0.0.1:$port/swagger-ui.html" -UseBasicParsing -TimeoutSec 3
		if ($response.StatusCode -ge 200 -and $response.StatusCode -lt 500) {
			$ready = $true
			break
		}
	} catch {
		# 기동 중이면 재시도
	}
}

if (-not $ready) {
	throw "앱이 포트 $port 에서 응답하지 않습니다. 로그: $logFile / $errorLogFile"
}

Write-Host "배포 완료: http://127.0.0.1:$port"
