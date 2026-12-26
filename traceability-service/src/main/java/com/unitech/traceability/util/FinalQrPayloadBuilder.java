package com.unitech.traceability.util;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.unitech.traceability.entity.FinishedProduct;

@Component
public class FinalQrPayloadBuilder {

    private final String publicBaseUrl;

    @Autowired
    public FinalQrPayloadBuilder(
            @Value("${app.public-base-url:}") String configuredBaseUrl,
            @Value("${app.public-gateway-port:8080}") int gatewayPort) {
        if (configuredBaseUrl != null && !configuredBaseUrl.isBlank()) {
            String trimmed = configuredBaseUrl.trim();
            this.publicBaseUrl = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
        } else {
            this.publicBaseUrl = "http://" + detectReachableHost() + ":" + gatewayPort;
        }
    }

    public FinalQrPayloadBuilder(String unusedTimezone) {
        this("", 8080);
    }

    public String buildPayload(FinishedProduct fp) {
        String qrId = fp.getMainQrId() != null ? fp.getMainQrId().trim() : "";
        return publicBaseUrl + "/api/traceability/public/qr/" + qrId + "/report.pdf";
    }

    private static String detectReachableHost() {
        try {
            String fallbackSiteLocal = null;
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback() || nif.isVirtual()) {
                    continue;
                }
                String display = nif.getDisplayName() != null ? nif.getDisplayName().toLowerCase() : "";
                if (display.contains("virtual") || display.contains("vmware") || display.contains("vbox")
                        || display.contains("hyper-v") || display.contains("docker") || display.contains("wsl")) {
                    continue;
                }
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address ipv4 && !ipv4.isLoopbackAddress() && !ipv4.isLinkLocalAddress()) {
                        if (ipv4.isSiteLocalAddress()) {
                            return ipv4.getHostAddress();
                        }
                        if (fallbackSiteLocal == null) {
                            fallbackSiteLocal = ipv4.getHostAddress();
                        }
                    }
                }
            }
            if (fallbackSiteLocal != null) {
                return fallbackSiteLocal;
            }
        } catch (Exception ignored) {
            // fallback to localhost
        }
        return "localhost";
    }
}
