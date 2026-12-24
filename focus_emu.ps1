Add-Type @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public class W {
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumWindowsProc cb, IntPtr p);
  public delegate bool EnumWindowsProc(IntPtr h, IntPtr p);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
}
"@
$found = $false
$cb = [W+EnumWindowsProc]{ param($h,$p)
  $sb = New-Object System.Text.StringBuilder 256
  [W]::GetWindowText($h, $sb, 256) | Out-Null
  if ($sb.ToString() -match 'Medium_Phone|Emulator') {
    Write-Host "Window: $($sb)"
    [W]::ShowWindow($h, 9) | Out-Null
    [W]::SetForegroundWindow($h) | Out-Null
    $script:found = $true
  }
  return $true
}
[W]::EnumWindows($cb, [IntPtr]::Zero) | Out-Null
Write-Host "focused=$found"
