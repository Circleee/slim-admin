$Host.UI.RawUI.WindowTitle = 'SlimAdmin Server'
Set-Location -LiteralPath $PSScriptRoot
mvn install -DskipTests
if ($LASTEXITCODE -eq 0) {
    mvn -pl slim-bootstrap spring-boot:run
}
