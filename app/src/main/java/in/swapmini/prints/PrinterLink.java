package in.swapmini.prints;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.regex.Pattern;
import javax.net.ssl.*;

/** MQTT 3.1.1 over TLS. The sole publish payload is a status request. */
final class PrinterLink {
  static class Rejected extends IOException {
    Rejected(String s) {
      super(s);
    }
  }

  interface Listener {
    void receive(String json);
  }

  private volatile Socket active;
  private volatile boolean stopped;

  void cancel() {
    stopped = true;
    Socket open = active;
    if (open != null)
      new Thread(
              () -> {
                try {
                  open.close();
                } catch (Exception ignored) {
                }
              })
          .start();
  }

  static boolean local(String addr) {
    String[] pieces = addr.split("\\.", -1);
    if (pieces.length != 4) return false;
    for (String p : pieces)
      if (!p.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(p) > 255) return false;
    int a = Integer.parseInt(pieces[0]), b = Integer.parseInt(pieces[1]);
    return a == 10 || a == 172 && b >= 16 && b <= 31 || a == 192 && b == 168;
  }

  static SSLSocketFactory trust(InputStream ca) throws Exception {
    KeyStore keys = KeyStore.getInstance(KeyStore.getDefaultType());
    keys.load(null, null);
    int n = 0;
    for (java.security.cert.Certificate cert :
        CertificateFactory.getInstance("X.509").generateCertificates(ca)) {
      X509Certificate c = (X509Certificate) cert;
      if (c.getSubjectX500Principal().equals(c.getIssuerX500Principal())
          && c.getBasicConstraints() >= 0) keys.setCertificateEntry("root" + n++, c);
    }
    if (n == 0) throw new GeneralSecurityException("Missing CA");
    TrustManagerFactory tm =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
    tm.init(keys);
    SSLContext sc = SSLContext.getInstance("TLS");
    sc.init(null, tm.getTrustManagers(), null);
    return sc.getSocketFactory();
  }

  static boolean matches(X509Certificate c, String serial) {
    String subject = c.getSubjectX500Principal().getName("RFC2253");
    return Pattern.compile("(?i)(?:^|(?<!\\\\),)CN=" + Pattern.quote(serial) + "(?:,|$)")
        .matcher(subject)
        .find();
  }

  void monitor(String addr, String serial, String pass, SSLSocketFactory factory, Listener sink)
      throws Exception {
    if (!local(addr) || !serial.matches("[A-Z0-9]{8,24}"))
      throw new Rejected("Check local IPv4 address and serial number.");
    try (Socket raw = new Socket()) {
      active = raw;
      if (stopped) return;
      raw.connect(new InetSocketAddress(addr, 8883), 8000);
      raw.setSoTimeout(12000);
      secureExchange(raw, serial, pass, factory, sink);
    } finally {
      active = null;
    }
  }

  void secureExchange(
      Socket raw, String serial, String pass, SSLSocketFactory factory, Listener sink)
      throws Exception {
    try (SSLSocket s = (SSLSocket) factory.createSocket(raw, serial, raw.getPort(), true)) {
      s.setSoTimeout(12000);
      s.startHandshake();
      X509Certificate leaf = (X509Certificate) s.getSession().getPeerCertificates()[0];
      leaf.checkValidity();
      if (!matches(leaf, serial))
        throw new Rejected("The printer certificate does not match that serial number.");
      if (!stopped) exchange(s.getInputStream(), s.getOutputStream(), serial, pass, sink);
    }
  }

  private static void field(OutputStream out, String text) throws IOException {
    byte[] b = text.getBytes(StandardCharsets.UTF_8);
    out.write(b.length >> 8);
    out.write(b.length);
    out.write(b);
  }

  private static void send(OutputStream out, int head, byte[] data) throws IOException {
    out.write(head);
    int n = data.length;
    do {
      int low = n % 128;
      n /= 128;
      out.write(low + (n == 0 ? 0 : 128));
    } while (n != 0);
    out.write(data);
    out.flush();
  }

  private static byte[] payload(DataInputStream in) throws IOException {
    int n = 0;
    for (int i = 0; i < 4; i++) {
      int a = in.readUnsignedByte();
      n |= (a & 127) << (7 * i);
      if (n > 524288) throw new IOException("Oversized report");
      if (a < 128) {
        byte[] b = new byte[n];
        in.readFully(b);
        return b;
      }
    }
    throw new IOException("Invalid length");
  }

  private static void status(OutputStream out, String serial) throws IOException {
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    field(body, "device/" + serial + "/request");
    body.write(
        "{\"pushing\":{\"sequence_id\":\"0\",\"command\":\"pushall\"}}"
            .getBytes(StandardCharsets.UTF_8));
    send(out, 0x30, body.toByteArray());
  }

  void exchange(InputStream input, OutputStream output, String serial, String pass, Listener sink)
      throws IOException {
    DataInputStream in = new DataInputStream(new BufferedInputStream(input));
    OutputStream out = new BufferedOutputStream(output);
    String topic = "device/" + serial + "/report";
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    field(body, "MQTT");
    body.write(new byte[] {4, (byte) 194, 0, 40});
    field(body, "swap" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
    field(body, "bblp");
    field(body, pass);
    send(out, 0x10, body.toByteArray());
    body.reset();
    if (in.readUnsignedByte() != 32) throw new IOException("Missing CONNACK");
    byte[] ack = payload(in);
    if (ack.length != 2 || ack[1] != 0)
      throw new Rejected("Sign-in refused. Check your LAN code and local access settings.");
    body.write(0);
    body.write(1);
    field(body, topic);
    body.write(0);
    send(out, 0x82, body.toByteArray());
    long lastPing = System.nanoTime(), lastReport = lastPing, lastRequest = lastPing;
    boolean subscribed = false;
    while (!stopped) {
      long now = System.nanoTime();
      if (now - lastReport > 75000000000L) throw new SocketTimeoutException("No reports");
      if (now - lastPing > 15000000000L) {
        send(out, 0xc0, new byte[0]);
        lastPing = now;
      }
      if (subscribed && now - lastRequest > 50000000000L) {
        status(out, serial);
        lastRequest = now;
      }
      int h;
      try {
        h = in.readUnsignedByte();
      } catch (SocketTimeoutException e) {
        continue;
      }
      byte[] b = payload(in);
      if (h == 0x90) {
        if (b.length != 3 || b[2] < 0)
          throw new Rejected("Status subscription rejected. Check local printer access.");
        subscribed = true;
        status(out, serial);
        lastRequest = System.nanoTime();
      } else if (h >> 4 == 3) {
        DataInputStream pkt = new DataInputStream(new ByteArrayInputStream(b));
        String name = pkt.readUTF();
        int qos = (h >> 1) & 3;
        if (qos == 1) send(out, 0x40, new byte[] {pkt.readByte(), pkt.readByte()});
        else if (qos != 0) throw new IOException("Unsupported QoS");
        if (topic.equals(name) && (h & 1) == 0) {
          lastReport = System.nanoTime();
          sink.receive(
              new String(b, b.length - pkt.available(), pkt.available(), StandardCharsets.UTF_8));
        }
      } else if (h == 0xe0) throw new EOFException();
    }
  }
}
