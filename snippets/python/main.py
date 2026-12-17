# SPDX-License-Identifier: Apache-2.0 OR MIT
# Copyright (C) 2026 Hsin-Hsien Lee
"""net_demo(): calls Kahlali's ICelNetwork / ICelLocation (read calls) through Chaquopy's Java bridge."""


_lines = []                          # output of this run (main() returns it to the screen)


def report(msg):
    _lines.append(msg)
    print(msg)                        # → logcat tag python.stdout
    try:
        from android.util import Log  # Chaquopy's Java bridge: also log under the CelSample tag, easy to filter
        Log.i("CelSample", msg)
    except ImportError:
        pass




LINK = {0: "none", 1: "Ethernet", 2: "Wi-Fi", 3: "cellular", 4: "hotspot", 5: "tunnel"}   # LinkType


# [snippet:net]
def net_demo():
    """Kahlali customer API (read calls) through the Java bridge, same calls as in Java. Not on Kahlali: say so, not an error."""
    from java import jclass
    CelBinder = jclass("com.coreedgelab.sample.periphpy.CelBinder")
    SecurityException = jclass("java.lang.SecurityException")

    b = CelBinder.bind("com.coreedgelab.cel.net.ICelNetwork", 3000)
    if b is None:
        report("ICelNetwork: cannot bind (this device does not run Kahlali)")
        return
    net = jclass("com.coreedgelab.cel.net.ICelNetwork$Stub").asInterface(b)
    try:
        st = net.getStatus()                 # read call: SecurityException if this app is not on the allowlist
        report("Network v%d, default route: %s" % (net.getInterfaceVersion(), LINK.get(st.defaultLink, "?")))
        for l in st.links:
            report("  %s connected=%s ip=%s" % (LINK.get(l.type, "?"), l.connected, l.ipv4))
        rec = net.getRecoveryStatus()        # healthy=False: the platform is recovering the link; pause your own retries
        report("Link recovery: %s" % ("healthy" if rec.healthy else "in progress, rung=%d" % rec.rung))
    except SecurityException as e:
        report("ICelNetwork: not authorized; add this app to the Kahlali API allowlist (%s)" % e.getMessage())
        return

    lb = CelBinder.bind("com.coreedgelab.cel.location.ICelLocation", 3000)
    if lb is not None:
        loc = jclass("com.coreedgelab.cel.location.ICelLocation$Stub").asInterface(lb)
        caps, s = loc.getCapabilities(), loc.getState()
        report("Location: GNSS=%s network location=%s master switch=%s satellites %d/%d" % (
            caps.hasGnss, caps.hasNetworkProvider, s.masterSwitchOn, s.satellitesUsed, s.satellitesVisible))
# [/snippet]


def main():
    _lines.clear()
    net_demo()
    return "\n".join(_lines)
