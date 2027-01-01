package in.swapmini.prints;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Local test only. The temporary CA is never included in the app. */
public final class TransportTest {
  static final String sn = "ABC123456789012";

  static void test(SSLServerSocket server, SSLSocketFactory tls, String testedSN, boolean ok)
      throws Exception {
    FutureTask<Boolean> check =
        new FutureTask<>(
            () -> {
              try (SSLSocket s = (SSLSocket) server.accept()) {
                s.setSoTimeout(8000);
                s.startHandshake();
                DataInputStream read = new DataInputStream(s.getInputStream());
                DataOutputStream write = new DataOutputStream(s.getOutputStream());
                int first = read.read();
                if (!ok) return first < 0;
                if (first != 16) return false;
                byte[] b = new byte[read.readUnsignedByte()];
                read.readFully(b);
                if (!new String(b, "UTF-8").contains("test-pass")) return false;
                write.write(new byte[] {32, 2, 0, 0});
                write.flush();
                if (read.readUnsignedByte() != 130) return false;
                b = new byte[read.readUnsignedByte()];
                read.readFully(b);
                String topic = "device/" + sn + "/report";
                if (!new String(b, "UTF-8").contains(topic)) return false;
                write.write(new byte[] {(byte) 144, 3, 0, 1, 0});
                write.flush();
                if (read.readUnsignedByte() != 48) return false;
                b = new byte[read.readUnsignedByte()];
                read.readFully(b);
                if (!new String(b, "UTF-8").contains("pushall")) return false;
                String payload = "{\"print\":{\"gcode_state\":\"PAUSE\"}}";
                write.writeByte(48);
                write.writeByte(payload.length() + 2 + topic.length());
                write.writeUTF(topic);
                write.writeBytes(payload);
                write.flush();
                return true;
              }
            });
    Thread t = new Thread(check);
    t.setDaemon(true);
    t.start();
    List<String> reports = new ArrayList<>();
    boolean fail = false;
    try (Socket client = new Socket(InetAddress.getLoopbackAddress(), server.getLocalPort())) {
      new PrinterLink().secureExchange(client, testedSN, "test-pass", tls, reports::add);
    } catch (PrinterLink.Rejected expected) {
      fail = true;
    } catch (EOFException success) {
    }
    if (!check.get(10, TimeUnit.SECONDS)
        || fail == ok
        || (ok && (reports.size() != 1 || !reports.get(0).contains("PAUSE"))))
      throw new AssertionError();
    System.out.println(
        ok
            ? "OK TLS loopback status exchange"
            : "OK wrong printer serial rejected before credentials");
  }

  public static void main(String[] args) throws Exception {
    char[] pw = "test-only".toCharArray();
    KeyStore keys = KeyStore.getInstance("PKCS12");
    try (InputStream in = new FileInputStream(args[0])) {
      keys.load(in, pw);
    }
    KeyManagerFactory m = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
    m.init(keys, pw);
    SSLContext ctx = SSLContext.getInstance("TLS");
    ctx.init(m.getKeyManagers(), null, null);
    try (SSLServerSocket server =
            (SSLServerSocket)
                ctx.getServerSocketFactory()
                    .createServerSocket(0, 5, InetAddress.getLoopbackAddress());
        InputStream ca = new FileInputStream(args[1])) {
      SSLSocketFactory tls = PrinterLink.trust(ca);
      test(server, tls, sn, true);
      test(server, tls, "OTHER1234567890", false);
    }
  }
}
