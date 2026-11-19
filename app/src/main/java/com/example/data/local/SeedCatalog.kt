package com.example.data.local

object SeedCatalog {
    const val BUNDLED_VERSION = "1.0.0"

    val categories: List<CommandCategoryEntity> = listOf(
        CommandCategoryEntity(
            id = "cat_1",
            titleFa = "اطلاعات سیستم و سخت‌افزار",
            subtitleFa = "مشخصات کامل سیستم، پردازنده، رم و زمان روشن شدن",
            iconKey = "hardware",
            accentHex = 0xFF1565C0L,
            sortOrder = 1
        ),
        CommandCategoryEntity(
            id = "cat_2",
            titleFa = "مدیریت IP، درگاه و DNS",
            subtitleFa = "تنظیم آدرس IP دستی، گیت‌وی و سرورهای DNS",
            iconKey = "network",
            accentHex = 0xFF0288D1L,
            sortOrder = 2
        ),
        CommandCategoryEntity(
            id = "cat_3",
            titleFa = "اشتراک‌گذاری شبکه (SMB)",
            subtitleFa = "مشاهده، ساخت و حذف پوشه‌های اشتراکی شبکه",
            iconKey = "share",
            accentHex = 0xFF00897BL,
            sortOrder = 3
        ),
        CommandCategoryEntity(
            id = "cat_4",
            titleFa = "آپدیت ویندوز و وصله‌ها",
            subtitleFa = "بررسی هات‌فیکس‌ها و وضعیت سرویس Windows Update",
            iconKey = "update",
            accentHex = 0xFF2E7D32L,
            sortOrder = 4
        ),
        CommandCategoryEntity(
            id = "cat_5",
            titleFa = "مدیریت Active Directory",
            subtitleFa = "کاربران دامنه، رمز عبور، آنلاک حساب و سیستم‌ها",
            iconKey = "ad",
            accentHex = 0xFF5E35B1L,
            sortOrder = 5
        ),
        CommandCategoryEntity(
            id = "cat_6",
            titleFa = "لاگ‌های رویداد و مانیتورینگ",
            subtitleFa = "بررسی لاگ‌های امنیتی، خطاهای سیستم و ورود ناموفق",
            iconKey = "events",
            accentHex = 0xFFD84315L,
            sortOrder = 6
        ),
        CommandCategoryEntity(
            id = "cat_7",
            titleFa = "سرویس‌ها و پردازش‌ها",
            subtitleFa = "مدیریت سرویس‌های فعال، مصرف CPU و بستن پردازش",
            iconKey = "services",
            accentHex = 0xFF00838FL,
            sortOrder = 7
        ),
        CommandCategoryEntity(
            id = "cat_8",
            titleFa = "شبکه، پورت‌ها و تست اتصال",
            subtitleFa = "پینگ، بررسی پورت‌های باز، Telnet و مسیریابی",
            iconKey = "ports",
            accentHex = 0xFF1E88E5L,
            sortOrder = 8
        ),
        CommandCategoryEntity(
            id = "cat_9",
            titleFa = "فایروال و امنیت ویندوز",
            subtitleFa = "وضعیت پروفایل‌های فایروال و باز کردن پورت ورودی",
            iconKey = "firewall",
            accentHex = 0xFFC62828L,
            sortOrder = 9
        ),
        CommandCategoryEntity(
            id = "cat_10",
            titleFa = "مدیریت SSH و تغییر پورت",
            subtitleFa = "راه‌اندازی سرویس OpenSSH و ویرایش فایل تنظیمات",
            iconKey = "ssh",
            accentHex = 0xFF37474FL,
            sortOrder = 10
        ),
        CommandCategoryEntity(
            id = "cat_11",
            titleFa = "مدیریت دیسک و فایل‌ها",
            subtitleFa = "مشاهده فضای درایوها و یافتن حجیم‌ترین فایل‌ها",
            iconKey = "disk",
            accentHex = 0xFFF57C00L,
            sortOrder = 11
        )
    )

    val commands: List<CommandItemEntity> = listOf(
        // 1) System Info and Hardware Resources
        CommandItemEntity(
            id = "cmd_1_1",
            categoryId = "cat_1",
            command = "Get-ComputerInfo",
            titleFa = "اطلاعات کامل سیستم و سخت‌افزار",
            descriptionFa = "نمایش مشخصات کامل سیستم‌عامل، مادربرد، بایوس و سخت‌افزار دستگاه",
            notesFa = "اجرای این دستور ممکن است چند ثانیه زمان ببرد.",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_1_2",
            categoryId = "cat_1",
            command = "Get-CimInstance Win32_OperatingSystem | Select-Object LastBootUpTime",
            titleFa = "زمان آخرین راه‌اندازی سیستم",
            descriptionFa = "نمایش تاریخ و ساعت دقیق آخرین روشن شدن یا ریستارت ویندوز",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_1_3",
            categoryId = "cat_1",
            command = "Get-CimInstance Win32_Processor | Select-Object Name, LoadPercentage",
            titleFa = "مدل پردازنده و درصد مصرف CPU",
            descriptionFa = "نمایش نام مدل پردازنده و میزان بار لحظه‌ای CPU به درصد",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_1_4",
            categoryId = "cat_1",
            command = "Get-CimInstance Win32_ComputerSystem | Select-Object TotalPhysicalMemory",
            titleFa = "میزان کل حافظه رم (RAM)",
            descriptionFa = "نمایش حجم کل حافظه فیزیکی نصب‌شده روی سیستم بر حسب بایت",
            sortOrder = 4
        ),

        // 2) IP, Gateway and DNS Management
        CommandItemEntity(
            id = "cmd_2_1",
            categoryId = "cat_2",
            command = "Get-NetIPAddress | Select-Object InterfaceAlias, IPAddress",
            titleFa = "مشاهده آدرس‌های IP فعال",
            descriptionFa = "نمایش تمام آدرس‌های IP اختصاص‌یافته به کارت‌های شبکه سیستم",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_2_2",
            categoryId = "cat_2",
            command = "Get-NetIPConfiguration",
            titleFa = "جزئیات کامل شبکه، Gateway و DNS",
            descriptionFa = "نمایش پیکربندی کامل شبکه شامل درگاه پیش‌فرض (Gateway) و سرورهای DNS",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_2_3",
            categoryId = "cat_2",
            command = "New-NetIPAddress -InterfaceAlias 'Ethernet' -IPAddress '192.168.1.50' -PrefixLength 24 -DefaultGateway '192.168.1.1'",
            titleFa = "تنظیم دستی IP استاتیک و Gateway",
            descriptionFa = "تنظیم آدرس IP ثابت، ساب‌نت ماسک (/24) و درگاه شبکه روی کارت شبکه Ethernet",
            notesFa = "نیاز به دسترسی Administrator دارد. نام کارت شبکه و IP را متناسب با شبکه خود تغییر دهید.",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_2_4",
            categoryId = "cat_2",
            command = "Set-DnsClientServerAddress -InterfaceAlias 'Ethernet' -ServerAddresses 8.8.8.8, 4.2.2.4",
            titleFa = "تغییر سرورهای DNS کارت شبکه",
            descriptionFa = "تنظیم آدرس‌های DNS دلخواه برای یک کارت شبکه مشخص",
            notesFa = "نیاز به دسترسی Administrator دارد.",
            sortOrder = 4
        ),

        // 3) Network Shares (SMB)
        CommandItemEntity(
            id = "cmd_3_1",
            categoryId = "cat_3",
            command = "Get-SmbShare",
            titleFa = "فهرست پوشه‌های اشتراکی شبکه",
            descriptionFa = "نمایش تمام پوشه‌ها و منابع به اشتراک گذاشته شده روی این سیستم",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_3_2",
            categoryId = "cat_3",
            command = "New-SmbShare -Name 'PublicShare' -Path 'C:\\Public' -FullAccess 'Everyone'",
            titleFa = "ایجاد اشتراک‌گذاری جدید با دسترسی کامل",
            descriptionFa = "ساخت یک پوشه اشتراکی جدید در شبکه با دسترسی کامل برای همه کاربران",
            notesFa = "هشدار امنیتی: دسترسی Everyone FullAccess را تنها در شبکه‌های مطمئن و با احتیاط استفاده کنید.",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_3_3",
            categoryId = "cat_3",
            command = "Remove-SmbShare -Name 'PublicShare' -Confirm:\$false",
            titleFa = "حذف اشتراک‌گذاری شبکه",
            descriptionFa = "لغو اشتراک‌گذاری یک پوشه بدون نمایش پیام تایید مجدد",
            notesFa = "فایل‌های اصلی پوشه حذف نمی‌شوند؛ تنها اشتراک شبکه برداشته می‌شود.",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_3_4",
            categoryId = "cat_3",
            command = "Get-SmbSession",
            titleFa = "مشاهده کاربران متصل به Shareها",
            descriptionFa = "نمایش کاربران و دستگاه‌هایی که هم‌اکنون به پوشه‌های اشتراکی شما متصل هستند",
            sortOrder = 4
        ),

        // 4) Windows Update Checks and Management
        CommandItemEntity(
            id = "cmd_4_1",
            categoryId = "cat_4",
            command = "Get-HotFix | Select-Object HotFixID, InstalledOn, Description",
            titleFa = "لیست آپدیت‌ها و وصله‌های امنیتی نصب‌شده",
            descriptionFa = "نمایش شناسه (KB)، تاریخ نصب و توضیحات آپدیت‌های ویندوز",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_4_2",
            categoryId = "cat_4",
            command = "Get-Service wuauserv",
            titleFa = "بررسی وضعیت سرویس Windows Update",
            descriptionFa = "نمایش وضعیت اجرا یا توقف سرویس اصلی به‌روزرسانی ویندوز",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_4_3",
            categoryId = "cat_4",
            command = "Restart-Service wuauserv",
            titleFa = "راه‌اندازی مجدد سرویس Windows Update",
            descriptionFa = "ریستارت کردن سرویس آپدیت ویندوز برای رفع خطاهای گیرکردن دانلود یا نصب",
            notesFa = "نیاز به دسترسی Administrator دارد.",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_4_4",
            categoryId = "cat_4",
            command = "Get-CimInstance -Namespace root\\ccm -ClassName SMS_Client",
            titleFa = "بررسی کلاینت مدیریت آپدیت SCCM",
            descriptionFa = "بررسی وضعیت کلاینت مدیریت متمرکز در محیط‌های سازمانی مجهز به SCCM",
            notesFa = "فقط در شبکه‌های سازمانی دارای SCCM/MECM خروجی دارد.",
            sortOrder = 4
        ),

        // 5) Active Directory (AD) Management
        CommandItemEntity(
            id = "cmd_5_1",
            categoryId = "cat_5",
            command = "Import-Module ActiveDirectory",
            titleFa = "بارگذاری ماژول Active Directory",
            descriptionFa = "فعال‌سازی دستورات مدیریت اکتیو دایرکتوری در محیط PowerShell",
            notesFa = "نیازمند نصب بودن ابزارهای RSAT یا اجرا روی Domain Controller است.",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_5_2",
            categoryId = "cat_5",
            command = "Get-ADUser -Filter * -Properties Enabled | Select-Object Name, SamAccountName, Enabled",
            titleFa = "فهرست کاربران دامنه و وضعیت فعال بودن",
            descriptionFa = "نمایش تمام کاربران Active Directory به همراه نام کاربری و وضعیت فعال/غیرفعال",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_5_3",
            categoryId = "cat_5",
            command = "Get-ADComputer -Filter * -Properties OperatingSystem | Select-Object Name, OperatingSystem",
            titleFa = "لیست کامپیوترهای دامنه و نسخه ویندوز",
            descriptionFa = "نمایش تمام سیستم‌های عضو دامنه به همراه سیستم‌عامل هرکدام",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_5_4",
            categoryId = "cat_5",
            command = "Get-ADUser -Identity <Username> -Properties PasswordLastSet, PasswordNeverExpires",
            titleFa = "بررسی آخرین تغییر رمز عبور کاربر",
            descriptionFa = "مشاهده زمان آخرین تغییر رمز و بررسی انقضای رمز عبور برای یک کاربر مشخص",
            notesFa = "عبارت <Username> را با نام کاربری واقعی جایگزین کنید.",
            sortOrder = 4
        ),
        CommandItemEntity(
            id = "cmd_5_5",
            categoryId = "cat_5",
            command = "Unlock-ADAccount -Identity <Username>",
            titleFa = "باز کردن قفل حساب کاربری (Unlock)",
            descriptionFa = "رفع مسدودیت حساب کاربری که به دلیل وارد کردن رمز اشتباه قفل شده است",
            notesFa = "عبارت <Username> را با نام کاربری قفل‌شده جایگزین کنید.",
            sortOrder = 5
        ),

        // 6) Event Logs and Monitoring
        CommandItemEntity(
            id = "cmd_6_1",
            categoryId = "cat_6",
            command = "Get-WinEvent -LogName Security -MaxEvents 20",
            titleFa = "۲۰ رویداد اخیر لاگ امنیتی (Security)",
            descriptionFa = "نمایش ۲۰ مورد از جدیدترین رویدادهای ثبت‌شده در بخش Security Event Viewer",
            notesFa = "برای مشاهده لاگ Security دسترسی Administrator ضروری است.",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_6_2",
            categoryId = "cat_6",
            command = "Get-WinEvent -FilterHashtable @{LogName='Security'; ID=4625} -MaxEvents 10",
            titleFa = "۱۰ تلاش ناموفق ورود به سیستم (Event 4625)",
            descriptionFa = "شناسایی ۱۰ مورد آخر از ورودهای ناموفق برای بررسی حملات احتمالی یا خطای رمز",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_6_3",
            categoryId = "cat_6",
            command = "Get-WinEvent -FilterHashtable @{LogName='System'; Level=2} -MaxEvents 15",
            titleFa = "۱۵ خطای اخیر لاگ سیستم (System Errors)",
            descriptionFa = "فیلتر کردن ۱۵ خطای بحرانی سطح ۲ در لاگ System برای عیب‌یابی",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_6_4",
            categoryId = "cat_6",
            command = "Get-WinEvent -FilterHashtable @{LogName='Application'; Level=2} -MaxEvents 10",
            titleFa = "۱۰ خطای اخیر نرم‌افزارها (Application Errors)",
            descriptionFa = "نمایش ۱۰ خطای اخیر ثبت‌شده توسط برنامه‌ها در لاگ Application",
            sortOrder = 4
        ),

        // 7) Services and Processes
        CommandItemEntity(
            id = "cmd_7_1",
            categoryId = "cat_7",
            command = "Get-Service | Where-Object Status -eq 'Running'",
            titleFa = "نمایش تمام سرویس‌های در حال اجرا",
            descriptionFa = "لیست تمام سرویس‌های ویندوز که وضعیت آن‌ها هم‌اکنون Running است",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_7_2",
            categoryId = "cat_7",
            command = "Restart-Service <ServiceName>",
            titleFa = "راه‌اندازی مجدد یک سرویس مشخص",
            descriptionFa = "توقف و شروع مجدد سرویس مورد نظر بدون نیاز به ریستارت سیستم",
            notesFa = "به جای <ServiceName> نام سرویس مانند Spooler یا W3SVC را قرار دهید.",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_7_3",
            categoryId = "cat_7",
            command = "Get-Process | Sort-Object CPU -Descending | Select-Object -First 10",
            titleFa = "۱۰ پردازش با بیشترین مصرف CPU",
            descriptionFa = "مرتب‌سازی پردازش‌ها بر اساس مصرف پردازنده و نمایش ۱۰ مورد اول",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_7_4",
            categoryId = "cat_7",
            command = "Stop-Process -Id <PID> -Force",
            titleFa = "بستن اجباری پردازش با شناسه PID",
            descriptionFa = "پایان دادن فوری به یک پردازش هنگ‌کرده با استفاده از شماره PID آن",
            notesFa = "با احتیاط استفاده شود؛ بستن پردازش‌های سیستمی می‌تواند باعث ناپایداری شود.",
            sortOrder = 4
        ),

        // 8) Networking, Ports and Connectivity Tests
        CommandItemEntity(
            id = "cmd_8_1",
            categoryId = "cat_8",
            command = "Test-Connection -ComputerName 8.8.8.8 -Count 4",
            titleFa = "تست پینگ به مقصد (Ping)",
            descriptionFa = "ارسال ۴ بسته ICMP برای بررسی پایداری ارتباط و تاخیر شبکه تا سرور 8.8.8.8",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_8_2",
            categoryId = "cat_8",
            command = "Get-NetTCPConnection -State Listen",
            titleFa = "نمایش تمام پورت‌های در حال گوش دادن (Listen)",
            descriptionFa = "بررسی تمام پورت‌های TCP باز که سرویس‌ها روی آن‌ها منتظر اتصال هستند",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_8_3",
            categoryId = "cat_8",
            command = "Test-NetConnection -ComputerName <IP> -Port <Port>",
            titleFa = "تست دسترسی به پورت مشخص (معادل Telnet)",
            descriptionFa = "بررسی باز بودن و امکان برقراری ارتباط با یک پورت خاص روی سرور مقصد",
            notesFa = "مقادیر <IP> و <Port> را پر کنید (مثلاً پورت 443 یا 3389).",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_8_4",
            categoryId = "cat_8",
            command = "tracert 8.8.8.8",
            titleFa = "مسیریابی بسته‌های شبکه (Traceroute)",
            descriptionFa = "نمایش تمام روترها و هاپ‌های میانی در مسیر رسیدن بسته به مقصد",
            sortOrder = 4
        ),

        // 9) Windows Firewall and Security
        CommandItemEntity(
            id = "cmd_9_1",
            categoryId = "cat_9",
            command = "Get-NetFirewallProfile | Select-Object Name, Enabled",
            titleFa = "بررسی وضعیت پروفایل‌های فایروال ویندوز",
            descriptionFa = "نمایش فعال یا غیرفعال بودن فایروال در سه پروفایل Domain، Public و Private",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_9_2",
            categoryId = "cat_9",
            command = "Set-NetFirewallProfile -Profile Domain,Public,Private -Enabled True",
            titleFa = "فعال‌سازی کامل فایروال در همه پروفایل‌ها",
            descriptionFa = "روشن کردن فایروال ویندوز برای تمام پروفایل‌های شبکه به صورت یکجا",
            notesFa = "نیاز به دسترسی Administrator دارد.",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_9_3",
            categoryId = "cat_9",
            command = "New-NetFirewallRule -DisplayName 'Allow Port 80' -Direction Inbound -Protocol TCP -LocalPort 80 -Action Allow",
            titleFa = "باز کردن پورت ورودی در فایروال",
            descriptionFa = "ایجاد یک قانون جدید در فایروال برای اجازه دادن به ترافیک ورودی TCP روی پورت ۸۰",
            notesFa = "شماره پورت و نام قانون را می‌توانید متناسب با نیاز تغییر دهید.",
            sortOrder = 3
        ),

        // 10) SSH Management and Port Change (Windows OpenSSH)
        CommandItemEntity(
            id = "cmd_10_1",
            categoryId = "cat_10",
            command = "Get-Service sshd",
            titleFa = "بررسی وضعیت سرویس OpenSSH Server",
            descriptionFa = "نمایش وضعیت اجرا یا توقف سرویس سرور SSH در ویندوز",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_10_2",
            categoryId = "cat_10",
            command = "Set-Service -Name sshd -StartupType 'Automatic'; Start-Service sshd",
            titleFa = "فعال‌سازی دائمی و اجرای سرویس SSH",
            descriptionFa = "تنظیم شروع خودکار سرویس sshd هنگام بوت ویندوز و اجرای فوری آن",
            notesFa = "نیاز به دسترسی Administrator دارد.",
            sortOrder = 2
        ),
        CommandItemEntity(
            id = "cmd_10_3",
            categoryId = "cat_10",
            command = "notepad C:\\ProgramData\\ssh\\sshd_config",
            titleFa = "باز کردن فایل تنظیمات SSH برای تغییر پورت",
            descriptionFa = "باز کردن فایل پیکربندی sshd_config در نوت‌پد برای ویرایش پورت یا دسترسی‌ها",
            notesFa = "پس از ذخیره تغییرات در فایل، حتماً سرویس sshd را ریستارت کنید.",
            sortOrder = 3
        ),
        CommandItemEntity(
            id = "cmd_10_4",
            categoryId = "cat_10",
            command = "Restart-Service sshd",
            titleFa = "راه‌اندازی مجدد سرویس SSH پس از تغییرات",
            descriptionFa = "اعمال تغییرات فایل sshd_config با ریستارت سرویس sshd",
            sortOrder = 4
        ),

        // 11) Disk and File Management
        CommandItemEntity(
            id = "cmd_11_1",
            categoryId = "cat_11",
            command = "Get-PSDrive -PSProvider FileSystem",
            titleFa = "نمایش درایوها و فضای آزاد دیسک",
            descriptionFa = "مشاهده تمام پارتیشن‌های فایل‌سیستم به همراه فضای مصرف‌شده و آزاد",
            sortOrder = 1
        ),
        CommandItemEntity(
            id = "cmd_11_2",
            categoryId = "cat_11",
            command = "Get-ChildItem -Path 'C:\\' -Recurse -File -ErrorAction SilentlyContinue | Sort-Object Length -Descending | Select-Object -First 5 FullName, Length",
            titleFa = "یافتن ۵ فایل حجیم در درایو C",
            descriptionFa = "جستجوی بازگشتی در درایو C و نمایش ۵ فایل بزرگ‌تر به همراه مسیر کامل",
            notesFa = "این دستور ممکن است روی دیسک‌های شلوغ کمی زمان‌بر باشد.",
            sortOrder = 2
        )
    )
}
