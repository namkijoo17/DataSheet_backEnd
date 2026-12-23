$ErrorActionPreference = "Stop"

$projectDir = "E:\DataSheet_Project\DataSheet_backEnd"
$deployDir = "E:\DataSheet_Project\deploy"
$configFile = "E:\DataSheet_Project\config\application.properties"
$jarSource = Join-Path $PSScriptRoot "..\build\libs\DataSheet-0.0.1-SNAPSHOT.jar"
$jarTarget = Join-Path $deployDir "DataSheet.jar"
$logFile = Join-Path $deployDir "app.log"
$errorLogFile = Join-Path $deployDir "app-error.log"
$port = 8080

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

function Resolve-JavaPath {
	$candidates = New-Object System.Collections.Generic.List[string]
	if ($env:JAVA_HOME) {
		$candidates.Add((Join-Path $env:JAVA_HOME "bin\java.exe"))
	}
	$javaCmd = Get-Command java -ErrorAction SilentlyContinue
	if ($javaCmd) {
		$candidates.Add($javaCmd.Source)
	}
	Get-ChildItem "C:\Program Files\Java","C:\Program Files\Eclipse Adoptium","C:\Program Files\Microsoft","C:\Program Files\Amazon Corretto" -Filter java.exe -Recurse -ErrorAction SilentlyContinue |
		ForEach-Object { $candidates.Add($_.FullName) }

	foreach ($candidate in ($candidates | Select-Object -Unique)) {
		if ((Test-Path $candidate) -and (Get-JavaMajorVersion $candidate) -ge 17) {
			return $candidate
		}
	}
	throw "JDK 17 이상 java.exe를 찾을 수 없습니다. 회사 서버에 JDK 17을 설치하세요."
}

if (-not (Test-Path $jarSource)) {
	throw "빌드된 jar를 찾을 수 없습니다: $jarSource"
}
if (-not (Test-Path $configFile)) {
	throw "회사 설정 파일이 없습니다: $configFile"
}

New-Item -ItemType Directory -Force -Path $deployDir | Out-Null

function Get-PortProcessIds([int]$listenPort) {
	$processIds = New-Object System.Collections.Generic.List[int]
	$listeners = Get-NetTCPConnection -LocalPort $listenPort -State Listen -ErrorAction SilentlyContinue
	foreach ($listener in $listeners) {
		if ($listener.OwningProcess -and $listener.OwningProcess -ne 0) {
			$processIds.Add([int]$listener.OwningProcess)
		}
	}

	$netstat = netstat -ano | Select-String ":$listenPort\s+.+LISTENING"
	foreach ($line in $netstat) {
		if ($line -match '\s+(\d+)\s*$') {
			$processIds.Add([int]$Matches[1])
		}
	}

	return $processIds | Select-Object -Unique
}

for ($attempt = 0; $attempt -lt 10; $attempt++) {
	$portProcessIds = @(Get-PortProcessIds $port)
	if ($portProcessIds.Count -eq 0) {
		break
	}
	foreach ($processId in $portProcessIds) {
		Write-Host "포트 $port 프로세스 종료: $processId"
		Stop-Process -Id $processId -Force -ErrorAction SilentlyContinue
		& taskkill.exe /F /PID $processId | Out-Null
	}
	Start-Sleep -Seconds 2
}

$remaining = @(Get-PortProcessIds $port)
if ($remaining.Count -gt 0) {
	throw "포트 $port 를 비우지 못했습니다. PID: $($remaining -join ', ')"
}
Copy-Item $jarSource $jarTarget -Force

$javaPath = Resolve-JavaPath
$configUri = "file:$($configFile.Replace('\', '/'))"
$workingDir = if (Test-Path $projectDir) { $projectDir } else { $deployDir }

Write-Host "Java: $javaPath"
Write-Host "설정: $configFile"
Write-Host "작업 폴더: $workingDir"

# Actions runner가 작업 종료 시 자식 프로세스를 끄지 않도록 분리해서 실행한다
$launcher = Join-Path $deployDir "start-app.cmd"
@(
	"@echo off"
	"cd /d `"$workingDir`""
	"`"$javaPath`" -jar `"$jarTarget`" --spring.config.additional-location=$configUri >> `"$logFile`" 2>> `"$errorLogFile`""
) | Set-Content -Path $launcher -Encoding ASCII

$created = ([wmiclass]"Win32_Process").Create("cmd.exe /c `"$launcher`"")
if ($created.ReturnValue -ne 0) {
	throw "앱 시작에 실패했습니다. Win32_Process 코드: $($created.ReturnValue)"
}
Write-Host "앱 프로세스 시작: $($created.ProcessId)"
Start-Sleep -Seconds 3
$started = Get-Process -Id $created.ProcessId -ErrorAction SilentlyContinue
if (-not $started) {
	Write-Host "시작 프로세스가 바로 종료되었습니다."
}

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
	Write-Host "----- app.log -----"
	if (Test-Path $logFile) { Get-Content $logFile -Tail 40 }
	Write-Host "----- app-error.log -----"
	if (Test-Path $errorLogFile) { Get-Content $errorLogFile -Tail 40 }
	throw "앱이 포트 $port 에서 응답하지 않습니다. 로그: $logFile / $errorLogFile"
}

Write-Host "배포 완료: http://127.0.0.1:$port"
