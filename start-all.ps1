$shell = if (Get-Command pwsh -ErrorAction SilentlyContinue) { 'pwsh' } else { 'powershell' }

wt -w 0 `
    new-tab --title 'SlimAdmin Server' --suppressApplicationTitle -d (Join-Path $PSScriptRoot 'server') $shell -NoExit -Command 'mvn install -DskipTests\; if ($LASTEXITCODE -eq 0) { mvn -pl slim-bootstrap spring-boot:run }' `
    ';' `
    new-tab --title 'SlimAdmin Web' --suppressApplicationTitle -d (Join-Path $PSScriptRoot 'web') $shell -NoExit -Command 'pnpm dev'
