package dev.devdeck.connection;

import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.NetworkInterface;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.catalina.connector.Connector;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "devdeck.network", name = "enabled", havingValue = "true")
class NetworkTlsConfiguration {
    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> networkTlsListeners(
            @Value("${devdeck.network.bind-address:}") String bindAddress,
            @Value("${devdeck.network.keystore:}") String keystore,
            @Value("${devdeck.network.keystore-password:}") String password,
            @Value("${devdeck.network.keystore-type:PKCS12}") String keystoreType,
            @Value("${devdeck.network.wifi-port:8443}") int wifiPort,
            @Value("${devdeck.network.usb-port:8444}") int usbPort) {
        if (bindAddress.isBlank() || keystore.isBlank() || password.isBlank())
            throw new IllegalArgumentException("Wi-Fi TLS requires an assigned private LAN address and a protected PKCS#12 keystore");
        if (wifiPort < 1 || wifiPort > 65535 || usbPort < 1 || usbPort > 65535
                || wifiPort == usbPort || wifiPort == 8080 || usbPort == 8080 || wifiPort == 8765 || usbPort == 8765)
            throw new IllegalArgumentException("TLS listener ports must be valid, unique and separate from the development and Agent ports");
        var certificateFile = Path.of(keystore);
        if (!Files.isRegularFile(certificateFile)) throw new IllegalArgumentException("Configured TLS keystore is unavailable");
        InetAddress address;
        try {
            address = InetAddress.getByName(bindAddress);
            if (address.isLoopbackAddress() || address.isAnyLocalAddress() || !isPrivateLanAddress(address)
                    || NetworkInterface.getByInetAddress(address) == null)
                throw new IllegalArgumentException("Wi-Fi listener must bind to an assigned private LAN address");
        } catch (java.net.UnknownHostException | java.net.SocketException e) {
            throw new IllegalArgumentException("Wi-Fi listener address is invalid", e);
        }
        return factory -> {
            factory.addAdditionalTomcatConnectors(
                    tlsConnector(address.getHostAddress(), wifiPort, certificateFile, password, keystoreType),
                    tlsConnector("127.0.0.1", usbPort, certificateFile, password, keystoreType));
        };
    }

    private boolean isPrivateLanAddress(InetAddress address) {
        if (address instanceof Inet4Address) {
            byte[] value = address.getAddress();
            int first = Byte.toUnsignedInt(value[0]);
            int second = Byte.toUnsignedInt(value[1]);
            return first == 10 || first == 172 && second >= 16 && second <= 31 || first == 192 && second == 168;
        }
        if (address instanceof Inet6Address) return (address.getAddress()[0] & 0xfe) == 0xfc;
        return false;
    }

    private Connector tlsConnector(String address, int port, Path keystore, String password, String type) {
        var connector = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
        connector.setScheme("https");
        connector.setSecure(true);
        connector.setPort(port);
        connector.setProperty("address", address);
        connector.setProperty("SSLEnabled", "true");
        var host = new SSLHostConfig();
        var certificate = new SSLHostConfigCertificate(host, SSLHostConfigCertificate.Type.UNDEFINED);
        certificate.setCertificateKeystoreFile(keystore.toString());
        certificate.setCertificateKeystorePassword(password);
        certificate.setCertificateKeystoreType(type);
        host.addCertificate(certificate);
        connector.addSslHostConfig(host);
        return connector;
    }
}
