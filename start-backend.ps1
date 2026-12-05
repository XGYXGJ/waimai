# Windows PowerShell 一键启动后端（自动从项目根目录 .env 加载密钥）
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
mvn -f "$PSScriptRoot\pom.xml" -pl waimai-server spring-boot:run
