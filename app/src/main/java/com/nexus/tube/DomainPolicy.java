package com.nexus.tube;

import java.util.Locale;

final class DomainPolicy {
    private DomainPolicy() {}
    static boolean within(String host, String domain) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals(domain) || h.endsWith("." + domain);
    }
    static boolean youtube(String host) {
        return within(host, "youtube.com") || within(host, "youtu.be");
    }
    static boolean ad(String host) {
        return within(host, "doubleclick.net")
            || within(host, "googlesyndication.com")
            || within(host, "googleadservices.com");
    }
}
