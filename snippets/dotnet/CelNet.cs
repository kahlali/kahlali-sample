// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
#if CEL_API
using Android.Content;
using Android.Util;
using Com.Coreedgelab.Cel.Location;
using Com.Coreedgelab.Cel.Net;

namespace PeriphSample;

// Kahlali customer API (ICelNetwork / ICelLocation, read calls).
// The types come from the C# binding generated from libs/cel-api-stubs.jar: Java's getStatus() is the property Status in C#,
// and ICelNetwork.Stub.AsInterface(binder) matches the Java code one to one. No JNI, no hand-written Java bridge.
static class CelNet
{
    const string Pkg = "com.coreedgelab.celshell";
    static readonly string[] LinkNames = { "none", "Ethernet", "Wi-Fi", "cellular", "hotspot", "tunnel" };

    // bindService answers through a callback: wrapped as "return once the binder is there". ⚠️ Blocks: call it from a background thread.
    // AndroidManifest.xml: keep <queries><package android:name="com.coreedgelab.celshell"/></queries> (the standard way to declare it).
    sealed class Conn : Java.Lang.Object, IServiceConnection
    {
        public readonly TaskCompletionSource<Android.OS.IBinder?> Bound = new();
        public void OnServiceConnected(ComponentName? n, Android.OS.IBinder? b) => Bound.TrySetResult(b);
        public void OnServiceDisconnected(ComponentName? n) { }
    }

    static Android.OS.IBinder? BindSvc(Context ctx, string action)
    {
        var c = new Conn();
        var i = new Intent(action).SetPackage(Pkg);
        if (!ctx.ApplicationContext!.BindService(i, c, Android.Content.Bind.AutoCreate)) return null;
        return c.Bound.Task.Wait(3000) ? c.Bound.Task.Result : null;
    }

    // [snippet:net]
    public static void Run(Context ctx, Action<string> report)
    {
        var b = BindSvc(ctx, "com.coreedgelab.cel.net.ICelNetwork");
        if (b == null) { report("ICelNetwork: cannot bind (this device does not run Kahlali)"); return; }
        var net = ICelNetwork.Stub.AsInterface(b)!;
        try
        {
            var st = net.Status!;                                 // read call: SecurityException if this app is not on the allowlist
            report($"Network v{net.InterfaceVersion}, default route: {LinkNames[st.DefaultLink]}");
            foreach (var l in st.Links ?? new List<LinkStatus>())
                report($"  {LinkNames[l.Type]} connected={l.Connected} ip={l.Ipv4}");
            var rec = net.RecoveryStatus!;                        // Healthy=false: the platform is recovering the link; pause your own retries
            report("Link recovery: " + (rec.Healthy ? "healthy" : $"in progress, rung={rec.Rung}"));
        }
        catch (Java.Lang.SecurityException e)
        {
            report("ICelNetwork: not authorized; add this app to the Kahlali API allowlist (" + e.Message + ")");
            return;
        }

        var lb = BindSvc(ctx, "com.coreedgelab.cel.location.ICelLocation");
        if (lb == null) return;
        var loc = ICelLocation.Stub.AsInterface(lb)!;
        var caps = loc.Capabilities!; var s = loc.State!;
        report($"Location: GNSS={caps.HasGnss} network location={caps.HasNetworkProvider} master switch={s.MasterSwitchOn} satellites {s.SatellitesUsed}/{s.SatellitesVisible}");
    }
    // [/snippet]
}
#endif
