Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System;
using System.Runtime.InteropServices;
using System.Text;
using System.Collections.Generic;
public static class EvoqiaWindows {
    delegate bool EnumWindowsCallback(IntPtr hwnd, IntPtr unused);
    [DllImport("user32.dll")] static extern bool EnumWindows(EnumWindowsCallback callback, IntPtr unused);
    [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr hwnd);
    [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern int GetWindowText(IntPtr hwnd, StringBuilder title, int count);
    [DllImport("user32.dll")] static extern bool IsIconic(IntPtr hwnd);
    [DllImport("user32.dll")] static extern bool ShowWindowAsync(IntPtr hwnd, int command);
    [DllImport("user32.dll")] static extern bool SetForegroundWindow(IntPtr hwnd);
    public sealed class Entry {
        public IntPtr Handle { get; set; }
        public string Title { get; set; }
        public override string ToString() { return Title; }
    }
    public static Entry[] Find() {
        var entries = new List<Entry>();
        EnumWindows((hwnd, ignored) => {
            if (IsWindowVisible(hwnd)) {
                var title = new StringBuilder(1024);
                if (GetWindowText(hwnd, title, title.Capacity) > 0)
                    entries.Add(new Entry { Handle = hwnd, Title = title.ToString() });
            }
            return true;
        }, IntPtr.Zero);
        return entries.ToArray();
    }
    public static bool Activate(IntPtr hwnd) {
        if (IsIconic(hwnd)) ShowWindowAsync(hwnd, 9);
        return SetForegroundWindow(hwnd);
    }
}
"@
$form = New-Object Windows.Forms.Form
$form.Text = 'Evoqia'
$form.ClientSize = [Drawing.Size]::new(380, 270)
$form.StartPosition = 'CenterScreen'
$form.TopMost = $true
$list = New-Object Windows.Forms.ListBox
$list.SetBounds(12, 12, 356, 170)
$form.Controls.Add($list)
$status = New-Object Windows.Forms.Label
$status.SetBounds(12, 228, 356, 34)
$form.Controls.Add($status)
$refresh = {
    $list.Items.Clear()
    $entries = [EvoqiaWindows]::Find() | Where-Object {
        $_.Handle -ne $form.Handle -and $_.Title -match 'Дивора|Divora|ChatGPT|Claude'
    }
    foreach ($entry in $entries) { [void]$list.Items.Add($entry) }
    $status.Text = if ($list.Items.Count) { 'Выбери окно и нажми «Перейти».' } else { 'Открой нужный чат в отдельном окне и обнови список.' }
}
$go = {
    if ($list.SelectedItem -and -not [EvoqiaWindows]::Activate($list.SelectedItem.Handle)) {
        $status.Text = 'Windows не переключила окно. Обнови список и повтори.'
    }
}
$open = New-Object Windows.Forms.Button
$open.Text = 'Перейти'
$open.SetBounds(12, 191, 170, 30)
$open.Add_Click($go)
$form.Controls.Add($open)
$update = New-Object Windows.Forms.Button
$update.Text = 'Обновить'
$update.SetBounds(198, 191, 170, 30)
$update.Add_Click($refresh)
$form.Controls.Add($update)
$list.Add_DoubleClick($go)
$form.Add_Shown($refresh)
[void]$form.ShowDialog()
