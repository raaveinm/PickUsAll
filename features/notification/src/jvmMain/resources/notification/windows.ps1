$ErrorActionPreference = 'Stop'
[Console]::InputEncoding = New-Object System.Text.UTF8Encoding($false)
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
$appId = 'com.raaveinm.picasso'
# Register the desktop application's display identity, independently of the JVM launcher name.
$identity = 'HKCU:\Software\Classes\AppUserModelId\' + $appId
New-Item -Path $identity -Force | Out-Null
New-ItemProperty -Path $identity -Name DisplayName -Value 'Pick Us All' -PropertyType String -Force | Out-Null

$references = @(
    'System.Runtime',
    'System.Runtime.WindowsRuntime',
    ($env:WINDIR + '\System32\WinMetadata\Windows.Foundation.winmd'),
    ($env:WINDIR + '\System32\WinMetadata\Windows.UI.winmd'),
    ($env:WINDIR + '\System32\WinMetadata\Windows.Data.winmd')
)
Add-Type -ReferencedAssemblies $references -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.Collections.Concurrent;
using System.Threading;
using System.Runtime.InteropServices;
using System.Runtime.InteropServices.ComTypes;
using System.Text;
using System.IO;
using Windows.Data.Xml.Dom;
using Windows.UI.Notifications;

// Classic desktop toasts require a Start-menu shortcut with the matching AppUserModelID.
[ComImport, Guid("00021401-0000-0000-C000-000000000046")]
internal class PicassoShellLink { }
[ComImport, Guid("000214F9-0000-0000-C000-000000000046"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IShellLinkW {
    void GetPath([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder path, int max, IntPtr findData, uint flags);
    void GetIDList(out IntPtr idList); void SetIDList(IntPtr idList);
    void GetDescription([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder text, int max);
    void SetDescription([MarshalAs(UnmanagedType.LPWStr)] string text);
    void GetWorkingDirectory([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder path, int max);
    void SetWorkingDirectory([MarshalAs(UnmanagedType.LPWStr)] string path);
    void GetArguments([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder text, int max);
    void SetArguments([MarshalAs(UnmanagedType.LPWStr)] string text);
    void GetHotkey(out short hotkey); void SetHotkey(short hotkey);
    void GetShowCmd(out int showCommand); void SetShowCmd(int showCommand);
    void GetIconLocation([Out, MarshalAs(UnmanagedType.LPWStr)] StringBuilder path, int max, out int index);
    void SetIconLocation([MarshalAs(UnmanagedType.LPWStr)] string path, int index);
    void SetRelativePath([MarshalAs(UnmanagedType.LPWStr)] string path, uint reserved);
    void Resolve(IntPtr window, uint flags);
    void SetPath([MarshalAs(UnmanagedType.LPWStr)] string path);
}
[StructLayout(LayoutKind.Sequential)]
internal struct PicassoPropertyKey { public Guid Format; public uint Id; }
[StructLayout(LayoutKind.Explicit, Size = 24)]
internal struct PicassoPropVariant {
    [FieldOffset(0)] public ushort Type;
    [FieldOffset(8)] public IntPtr Text;
}
[ComImport, Guid("886D8EEB-8CF2-4446-8D02-CDBA1DBDCF99"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IPicassoPropertyStore {
    void GetCount(out uint count); void GetAt(uint index, out PicassoPropertyKey key);
    void GetValue(ref PicassoPropertyKey key, out PicassoPropVariant value);
    void SetValue(ref PicassoPropertyKey key, ref PicassoPropVariant value); void Commit();
}

public static class PicassoToastBridge {
    public static readonly ConcurrentQueue<string> Activated = new ConcurrentQueue<string>();
    public static readonly ConcurrentQueue<string> Commands = new ConcurrentQueue<string>();
    public static volatile bool Ended;
    public static void StartInput() {
        var reader = new Thread(() => {
            string line;
            while ((line = Console.In.ReadLine()) != null) Commands.Enqueue(line);
            Ended = true;
        });
        reader.IsBackground = true; reader.Start();
    }
    private static readonly Dictionary<string, ToastNotification> Toasts = new Dictionary<string, ToastNotification>();
    private static ToastNotifier notifier;
    private static string appId;
    [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
    private static extern int SetCurrentProcessExplicitAppUserModelID(string id);
    public static void Initialize(string id, string launcher) {
        appId = id;
        Marshal.ThrowExceptionForHR(SetCurrentProcessExplicitAppUserModelID(id));
        if (!String.IsNullOrEmpty(launcher) && File.Exists(launcher)) {
            var shortcut = (IShellLinkW)new PicassoShellLink();
            shortcut.SetPath(launcher);
            shortcut.SetWorkingDirectory(Path.GetDirectoryName(launcher));
            var propertyStore = (IPicassoPropertyStore)shortcut;
            var key = new PicassoPropertyKey { Format = new Guid("9F4C2855-9F79-4B39-A8D0-E1D42DE1D5F3"), Id = 5 };
            var value = new PicassoPropVariant { Type = 31, Text = Marshal.StringToCoTaskMemUni(id) };
            try { propertyStore.SetValue(ref key, ref value); propertyStore.Commit(); }
            finally { Marshal.FreeCoTaskMem(value.Text); }
            string path = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), "Pick Us All Notifications.lnk");
            ((IPersistFile)shortcut).Save(path, true);
            Marshal.FinalReleaseComObject(shortcut);
        }
        notifier = ToastNotificationManager.CreateToastNotifier(id);
    }
    public static bool Allowed() { return notifier.Setting == NotificationSetting.Enabled; }
    public static void Show(string xml, string tag) {
        if (!Allowed()) throw new InvalidOperationException("Notifications disabled by Windows settings");
        var document = new XmlDocument(); document.LoadXml(xml);
        var toast = new ToastNotification(document); toast.Tag = tag; toast.Group = "picasso";
        toast.Activated += (sender, args) => Activated.Enqueue(tag);
        Toasts[tag] = toast; notifier.Show(toast);
    }
    public static void Remove(string tag) { ToastNotificationManager.History.Remove(tag, "picasso", appId); Toasts.Remove(tag); }
    public static void RemoveAll() { ToastNotificationManager.History.Clear(appId); Toasts.Clear(); }
}
'@
[PicassoToastBridge]::Initialize($appId, $env:PICASSO_NOTIFICATION_LAUNCHER)
$routes = @{}
function Emit($value) { [Console]::WriteLine(($value | ConvertTo-Json -Depth 10 -Compress)) }
function TagFor([string] $id) {
    $hash = [System.Security.Cryptography.SHA256]::Create()
    try { return ([BitConverter]::ToString($hash.ComputeHash([Text.Encoding]::UTF8.GetBytes($id)))).Replace('-', '').Substring(0, 16) }
    finally { $hash.Dispose() }
}
[PicassoToastBridge]::StartInput()
while ($true) {
    $activated = ''
    while ([PicassoToastBridge]::Activated.TryDequeue([ref] $activated)) {
        if ($routes.ContainsKey($activated)) { Emit @{ activation = $routes[$activated] } }
    }
    $line = ''
    if (-not [PicassoToastBridge]::Commands.TryDequeue([ref] $line)) {
        if ([PicassoToastBridge]::Ended) { break }
        Start-Sleep -Milliseconds 50
        continue
    }
    $command = $line | ConvertFrom-Json
    $success = $true
    $permission = 'GRANTED'
    try {
        switch ($command.operation) {
            { $_ -in 'permission', 'requestPermission' } {
                if (-not [PicassoToastBridge]::Allowed()) { $permission = 'DENIED' }
            }
            'show' {
                $notification = $command.notification
                $tag = TagFor $notification.id
                $title = [Security.SecurityElement]::Escape([string] $notification.title)
                $body = [Security.SecurityElement]::Escape(([string] $notification.body -replace '[\x00-\x08\x0B\x0C\x0E-\x1F\uFFFE\uFFFF]', ''))
                $xml = '<toast><visual><binding template="ToastGeneric"><text>' + $title + '</text><text>' + $body + '</text></binding></visual></toast>'
                $routes[$tag] = @{ id = $notification.id; target = $notification.target }
                [PicassoToastBridge]::Show($xml, $tag)
            }
            'remove' { $tag = TagFor $command.id; [PicassoToastBridge]::Remove($tag); $routes.Remove($tag) }
            'removeAll' { [PicassoToastBridge]::RemoveAll(); $routes.Clear() }
            default { $success = $false }
        }
    } catch { $success = $false; $permission = 'UNAVAILABLE'; [Console]::Error.WriteLine($_.Exception.Message) }
    Emit @{ requestId = $command.requestId; success = $success; permission = $permission }
}
