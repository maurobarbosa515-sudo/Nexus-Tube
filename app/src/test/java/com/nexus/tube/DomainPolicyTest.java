package com.nexus.tube;
import org.junit.Test;
import static org.junit.Assert.*;
public class DomainPolicyTest {
    @Test public void validHosts() {
        assertTrue(DomainPolicy.youtube("m.youtube.com"));
        assertTrue(DomainPolicy.youtube("YOUTU.BE"));
        assertFalse(DomainPolicy.youtube("youtube.com.example.org"));
        assertFalse(DomainPolicy.youtube("notyoutube.com"));
        assertFalse(DomainPolicy.youtube(null));
    }
    @Test public void filterDoesNotBlockMediaOrLogin() {
        assertTrue(DomainPolicy.ad("googleads.g.doubleclick.net"));
        assertTrue(DomainPolicy.ad("pagead2.googlesyndication.com"));
        assertFalse(DomainPolicy.ad("rr1.googlevideo.com"));
        assertFalse(DomainPolicy.ad("i.ytimg.com"));
        assertFalse(DomainPolicy.ad("accounts.google.com"));
        assertFalse(DomainPolicy.ad("doubleclick.net.example.org"));
    }
}
