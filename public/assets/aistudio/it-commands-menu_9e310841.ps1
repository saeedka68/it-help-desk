# Windows IT Commands Reference Menu (PowerShell)
# Run this script from an elevated PowerShell window (Run as Administrator).

# Check for Administrator rights
$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $isAdmin) {
    Write-Host "Please run this script as Administrator!" -ForegroundColor Red
    Write-Host "Right-click PowerShell -> Run as Administrator, then run the script again." -ForegroundColor Yellow
    Read-Host "Press Enter to exit"
    exit
}

function Show-Banner {
    Clear-Host
    Write-Host "====================================================" -ForegroundColor Cyan
    Write-Host "    Windows IT Commands Guide (PowerShell)          " -ForegroundColor Green
    Write-Host "====================================================" -ForegroundColor Cyan
}

function Pause-Script {
    Write-Host ""
    Write-Host "Press Enter to return to the main menu..." -ForegroundColor Yellow
    Read-Host | Out-Null
}

function Show-Cmd {
    param(
        [string]$Command,
        [string]$Description
    )
    Write-Host $Command -ForegroundColor Green
    Write-Host "  -> $Description"
}

do {
    Show-Banner
    Write-Host "Please choose a category:" -ForegroundColor Yellow
    Write-Host "1) System Info and Hardware Resources"
    Write-Host "2) IP, Gateway and DNS Management (Network Config)"
    Write-Host "3) Network Shares (SMB)"
    Write-Host "4) Windows Update Checks and Management"
    Write-Host "5) Active Directory (AD) Management"
    Write-Host "6) Event Logs and Monitoring"
    Write-Host "7) Services and Processes"
    Write-Host "8) Networking, Ports and Connectivity Tests"
    Write-Host "9) Windows Firewall and Security"
    Write-Host "10) SSH Management and Port Change (Windows OpenSSH)"
    Write-Host "11) Disk and File Management"
    Write-Host "0) Exit"
    Write-Host "----------------------------------------------------" -ForegroundColor Cyan

    $choice = Read-Host "Your choice (0-11)"

    switch ($choice) {
        '1' {
            Show-Banner
            Write-Host "--- System Info and Hardware Resources ---" -ForegroundColor Blue
            Show-Cmd "Get-ComputerInfo" "Show full OS and hardware information"
            Show-Cmd "Get-CimInstance Win32_OperatingSystem | Select-Object LastBootUpTime" "Show last boot time"
            Show-Cmd "Get-CimInstance Win32_Processor | Select-Object Name, LoadPercentage" "Show current CPU load percentage"
            Show-Cmd "Get-CimInstance Win32_ComputerSystem | Select-Object TotalPhysicalMemory" "Show total installed RAM (in bytes)"
            Pause-Script
        }
        '2' {
            Show-Banner
            Write-Host "--- IP, Gateway and DNS Management ---" -ForegroundColor Blue
            Show-Cmd "Get-NetIPAddress | Select-Object InterfaceAlias, IPAddress" "Show all active IP addresses on network adapters"
            Show-Cmd "Get-NetIPConfiguration" "Show full network details including Gateway and DNS servers"
            Show-Cmd "New-NetIPAddress -InterfaceAlias 'Ethernet' -IPAddress '192.168.1.50' -PrefixLength 24 -DefaultGateway '192.168.1.1'" "Set a static IP address and Gateway manually"
            Show-Cmd "Set-DnsClientServerAddress -InterfaceAlias 'Ethernet' -ServerAddresses 8.8.8.8, 4.2.2.4" "Change DNS servers of a network adapter"
            Pause-Script
        }
        '3' {
            Show-Banner
            Write-Host "--- Network Shares (SMB) ---" -ForegroundColor Blue
            Show-Cmd "Get-SmbShare" "List all shared folders and resources on this machine"
            Show-Cmd "New-SmbShare -Name 'PublicShare' -Path 'C:\Public' -FullAccess 'Everyone'" "Create a new share with full public access (use with caution)"
            Show-Cmd "Remove-SmbShare -Name 'PublicShare' -Confirm:`$false" "Remove a network share"
            Show-Cmd "Get-SmbSession" "Show users and machines currently connected to your shares"
            Pause-Script
        }
        '4' {
            Show-Banner
            Write-Host "--- Windows Update Checks and Management ---" -ForegroundColor Blue
            Show-Cmd "Get-HotFix | Select-Object HotFixID, InstalledOn, Description" "List installed updates and security hotfixes"
            Show-Cmd "Get-Service wuauserv" "Check the Windows Update service status"
            Show-Cmd "Restart-Service wuauserv" "Restart the Windows Update service"
            Show-Cmd "Get-CimInstance -Namespace root\ccm -ClassName SMS_Client" "Check the update management client status (SCCM environments only)"
            Pause-Script
        }
        '5' {
            Show-Banner
            Write-Host "--- Active Directory (AD) Management ---" -ForegroundColor Blue
            Show-Cmd "Import-Module ActiveDirectory" "Load the AD management module (requires RSAT)"
            Show-Cmd "Get-ADUser -Filter * -Properties Enabled | Select-Object Name, SamAccountName, Enabled" "List all directory users and whether they are enabled"
            Show-Cmd "Get-ADComputer -Filter * -Properties OperatingSystem | Select-Object Name, OperatingSystem" "List all domain computers with their OS version"
            Show-Cmd "Get-ADUser -Identity <Username> -Properties PasswordLastSet, PasswordNeverExpires" "Check when a user last changed their password"
            Show-Cmd "Unlock-ADAccount -Identity <Username>" "Unlock a locked user account"
            Pause-Script
        }
        '6' {
            Show-Banner
            Write-Host "--- Event Logs and Monitoring ---" -ForegroundColor Blue
            Show-Cmd "Get-WinEvent -LogName Security -MaxEvents 20" "Show the last 20 events of the Security log"
            Show-Cmd "Get-WinEvent -FilterHashtable @{LogName='Security'; ID=4625} -MaxEvents 10" "Find the last 10 failed logon attempts (Event ID 4625)"
            Show-Cmd "Get-WinEvent -FilterHashtable @{LogName='System'; Level=2} -MaxEvents 15" "Show the last 15 errors (Level 2) in the System log"
            Show-Cmd "Get-WinEvent -FilterHashtable @{LogName='Application'; Level=2} -MaxEvents 10" "Show the last 10 errors in the Application log"
            Pause-Script
        }
        '7' {
            Show-Banner
            Write-Host "--- Services and Processes ---" -ForegroundColor Blue
            Show-Cmd "Get-Service | Where-Object Status -eq 'Running'" "Show all running services"
            Show-Cmd "Restart-Service <ServiceName>" "Restart a specific service"
            Show-Cmd "Get-Process | Sort-Object CPU -Descending | Select-Object -First 10" "Show the top 10 CPU-consuming processes"
            Show-Cmd "Stop-Process -Id <PID> -Force" "Forcefully kill a process by PID"
            Pause-Script
        }
        '8' {
            Show-Banner
            Write-Host "--- Networking, Ports and Connectivity Tests ---" -ForegroundColor Blue
            Show-Cmd "Test-Connection -ComputerName 8.8.8.8 -Count 4" "Ping a destination"
            Show-Cmd "Get-NetTCPConnection -State Listen" "Show all listening ports"
            Show-Cmd "Test-NetConnection -ComputerName <IP> -Port <Port>" "Test access to a specific port on a server (Telnet equivalent)"
            Show-Cmd "tracert 8.8.8.8" "Trace the packet route to a destination"
            Pause-Script
        }
        '9' {
            Show-Banner
            Write-Host "--- Windows Firewall and Security ---" -ForegroundColor Blue
            Show-Cmd "Get-NetFirewallProfile | Select-Object Name, Enabled" "Check the status of the Windows Firewall profiles"
            Show-Cmd "Set-NetFirewallProfile -Profile Domain,Public,Private -Enabled True" "Enable the Windows Firewall on all profiles"
            Show-Cmd "New-NetFirewallRule -DisplayName 'Allow Port 80' -Direction Inbound -Protocol TCP -LocalPort 80 -Action Allow" "Open an inbound port in the firewall"
            Pause-Script
        }
        '10' {
            Show-Banner
            Write-Host "--- SSH Service Management (OpenSSH Server) ---" -ForegroundColor Blue
            Show-Cmd "Get-Service sshd" "Check the SSH service status"
            Show-Cmd "Set-Service -Name sshd -StartupType 'Automatic'; Start-Service sshd" "Enable SSH permanently and start the service"
            Show-Cmd "notepad C:\ProgramData\ssh\sshd_config" "Open the config file to change the port"
            Show-Cmd "Restart-Service sshd" "Restart the SSH service after changes"
            Pause-Script
        }
        '11' {
            Show-Banner
            Write-Host "--- Disk and File Management ---" -ForegroundColor Blue
            Show-Cmd "Get-PSDrive -PSProvider FileSystem" "Show drives and their free space"
            Show-Cmd "Get-ChildItem -Path 'C:\' -Recurse -File -ErrorAction SilentlyContinue | Sort-Object Length -Descending | Select-Object -First 5 FullName, Length" "Find the 5 largest files on drive C (can be slow)"
            Pause-Script
        }
        '0' {
            Write-Host "`nGoodbye!" -ForegroundColor Green
        }
        default {
            Write-Host "`nInvalid choice. Please enter a number from 0 to 11." -ForegroundColor Red
            Start-Sleep -Seconds 2
        }
    }
} until ($choice -eq '0')
