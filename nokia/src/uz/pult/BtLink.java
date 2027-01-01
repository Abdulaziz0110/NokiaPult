package uz.pult;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Vector;

import javax.bluetooth.BluetoothStateException;
import javax.bluetooth.DeviceClass;
import javax.bluetooth.DiscoveryAgent;
import javax.bluetooth.DiscoveryListener;
import javax.bluetooth.LocalDevice;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;

/**
 * Bluetooth (JSR-82) orqali PultKoprik (Android) bilan aloqa.
 * Protokol: so'rov "GET /api/...\n", javob "<uzunlik>\n" + UTF-8 baytlar.
 */
public final class BtLink implements BtApi, DiscoveryListener {

    /** PultKoprik xizmati UUID (Android tomonda ham aynan shu). */
    public static final String SERVICE_UUID = "6e6f6b6961706f6c7400000000000001";
    private static final int MAX_FRAME = 96 * 1024;
    private static final long INQUIRY_TIMEOUT = 40000L;
    private static final long SEARCH_TIMEOUT = 20000L;

    private static String cachedUrl;
    private static String cachedFor;

    private final Object lock = new Object();
    private String target;
    private StreamConnection conn;
    private InputStream in;
    private OutputStream out;

    // qidiruv holati
    private final Vector found = new Vector();
    private final Vector phones = new Vector();
    private boolean inquiryDone;
    private int inquiryCode;
    private boolean searchDone;
    private String foundUrl;
    private int searchCode;

    public BtLink() {
    }

    public void setTarget(String address) {
        target = address;
    }

    // ---------------- Transport ----------------

    public String get(String path) throws IOException {
        boolean known = conn != null || cachedUrl != null && cachedFor.equals(target);
        try {
            return exchange(path);
        } catch (IOException first) {
            close();
            if (!known) {
                throw first; // hozirgina qidirildi: qayta qidirish faqat kutishni cho'zadi
            }
            // ulanish uzilgan yoki kanal o'zgargan bo'lishi mumkin - qayta qidirib bir marta urinamiz
            cachedUrl = null;
            return exchange(path);
        }
    }

    private String exchange(String path) throws IOException {
        ensureConnected();
        out.write(PultCore.utf8(PultCore.btRequest(path)));
        out.flush();
        int len = readHeader();
        if (len < 0 || len > MAX_FRAME) {
            throw new IOException("Noto'g'ri javob uzunligi");
        }
        byte[] buf = new byte[len];
        int off = 0;
        while (off < len) {
            int n = in.read(buf, off, len - off);
            if (n < 0) {
                throw new IOException("Ulanish uzildi");
            }
            off += n;
        }
        return PultCore.fromUtf8(buf, len);
    }

    private int readHeader() throws IOException {
        StringBuffer sb = new StringBuffer();
        while (true) {
            int b = in.read();
            if (b < 0) {
                throw new IOException("Ulanish uzildi");
            }
            if (b == '\n') {
                break;
            }
            if (b != '\r') {
                sb.append((char) b);
            }
            if (sb.length() > 10) {
                throw new IOException("Noto'g'ri javob sarlavhasi");
            }
        }
        return PultCore.parseFrameLength(sb.toString());
    }

    private void ensureConnected() throws IOException {
        if (conn != null) {
            return;
        }
        if (target == null || target.length() == 0) {
            throw new IOException("Bluetooth qurilma tanlanmagan");
        }
        String url = cachedUrl;
        if (url == null || !target.equals(cachedFor)) {
            url = findServiceUrl(target);
            cachedUrl = url;
            cachedFor = target;
        }
        conn = (StreamConnection) Connector.open(url, Connector.READ_WRITE, true);
        in = conn.openInputStream();
        out = conn.openOutputStream();
    }

    public void close() {
        try {
            if (in != null) {
                in.close();
            }
        } catch (IOException ignored) {
            // muhim emas
        }
        try {
            if (out != null) {
                out.close();
            }
        } catch (IOException ignored) {
            // muhim emas
        }
        try {
            if (conn != null) {
                conn.close();
            }
        } catch (IOException ignored) {
            // muhim emas
        }
        in = null;
        out = null;
        conn = null;
    }

    // ---------------- qidiruv ----------------

    private static final class Addr extends RemoteDevice {
        Addr(String address) {
            super(address);
        }
    }

    private String findServiceUrl(String address) throws IOException {
        DiscoveryAgent agent = agent();
        synchronized (lock) {
            searchDone = false;
            foundUrl = null;
            searchCode = -1;
        }
        UUID[] uuids = new UUID[] {new UUID(SERVICE_UUID, false)};
        agent.searchServices(null, uuids, new Addr(address), this);
        long end = System.currentTimeMillis() + SEARCH_TIMEOUT;
        synchronized (lock) {
            while (!searchDone && System.currentTimeMillis() < end) {
                try {
                    lock.wait(500);
                } catch (InterruptedException e) {
                    break;
                }
            }
            if (foundUrl != null) {
                return foundUrl;
            }
            if (searchCode == SERVICE_SEARCH_DEVICE_NOT_REACHABLE) {
                throw new IOException("Redmi javob bermadi (Bluetooth yoqilganmi, yaqinmi, manzil to'g'rimi?)");
            }
            throw new IOException("Redmi da PultKoprik > Ko'prik xizmati yoqilmagan");
        }
    }

    private static DiscoveryAgent agent() throws IOException {
        try {
            return LocalDevice.getLocalDevice().getDiscoveryAgent();
        } catch (BluetoothStateException e) {
            throw new IOException("Nokia da Bluetooth o'chiq. Telefon sozlamalarida yoqing.");
        }
    }

    public String[] locate() throws IOException {
        DiscoveryAgent agent = agent();
        Vector list = new Vector();
        Vector addrs = new Vector();
        addAll(agent.retrieveDevices(DiscoveryAgent.PREKNOWN), list, addrs);
        addAll(agent.retrieveDevices(DiscoveryAgent.CACHED), list, addrs);
        if (list.size() == 0) {
            // ba'zi Nokia lar bog'langan telefonlarni Java ga bermaydi: atrofdagi ko'rinadigan telefonlar qidiriladi
            inquire(agent);
            addAll(copy(phones), list, addrs);
        }
        if (list.size() == 0) {
            throw new IOException("Redmi ko'rinmadi. Redmi da PultKoprik > Ko'rinadigan qilish ni bosib, qayta urining. "
                    + "Yoki Sozlamalar > Bluetooth qurilma > Manzilni yozish");
        }
        IOException why = null;
        for (int i = 0; i < list.size(); i++) {
            String[] d = (String[]) list.elementAt(i);
            try {
                cachedUrl = findServiceUrl(d[1]);
                cachedFor = d[1];
                return d;
            } catch (IOException e) {
                why = e;
            }
        }
        throw list.size() == 1 ? why : new IOException("bog'langan telefonlarda PultKoprik topilmadi");
    }

    public Vector devices(boolean inquiry) throws IOException {
        DiscoveryAgent agent = agent();
        Vector result = new Vector();
        Vector addrs = new Vector();
        addAll(agent.retrieveDevices(DiscoveryAgent.PREKNOWN), result, addrs);
        addAll(agent.retrieveDevices(DiscoveryAgent.CACHED), result, addrs);
        if (inquiry) {
            close(); // ochiq ulanish atrofni qidirishga xalaqit beradi
            inquire(agent);
            addAll(copy(found), result, addrs);
        }
        return result;
    }

    /** Atrofdagi ko'rinadigan qurilmalar: hammasi found ga, telefonlar phones ga yig'iladi. */
    private void inquire(DiscoveryAgent agent) throws IOException {
        synchronized (lock) {
            found.removeAllElements();
            phones.removeAllElements();
            inquiryDone = false;
            inquiryCode = INQUIRY_COMPLETED;
        }
        agent.startInquiry(DiscoveryAgent.GIAC, this);
        long end = System.currentTimeMillis() + INQUIRY_TIMEOUT;
        synchronized (lock) {
            while (!inquiryDone && System.currentTimeMillis() < end) {
                try {
                    lock.wait(500);
                } catch (InterruptedException e) {
                    break;
                }
            }
        }
        if (!inquiryDone) {
            agent.cancelInquiry(this);
        }
        if (inquiryCode == INQUIRY_ERROR && found.size() == 0) {
            throw new IOException("Nokia atrofni qidira olmadi. Bluetooth ni o'chirib yoqing va qayta urining");
        }
    }

    private RemoteDevice[] copy(Vector v) {
        synchronized (lock) {
            RemoteDevice[] arr = new RemoteDevice[v.size()];
            for (int i = 0; i < arr.length; i++) {
                arr[i] = (RemoteDevice) v.elementAt(i);
            }
            return arr;
        }
    }

    private static void addAll(RemoteDevice[] arr, Vector result, Vector addrs) {
        if (arr == null) {
            return;
        }
        for (int i = 0; i < arr.length; i++) {
            String a = arr[i].getBluetoothAddress();
            if (a == null || addrs.indexOf(a) >= 0) {
                continue;
            }
            addrs.addElement(a);
            String name;
            try {
                name = arr[i].getFriendlyName(false);
            } catch (IOException e) {
                name = null;
            }
            if (name == null || name.length() == 0) {
                name = a;
            }
            result.addElement(new String[] {name, a});
        }
    }

    // ---------------- DiscoveryListener ----------------

    public void deviceDiscovered(RemoteDevice btDevice, DeviceClass cod) {
        synchronized (lock) {
            found.addElement(btDevice);
            if (cod == null || cod.getMajorDeviceClass() == 0x200) {
                phones.addElement(btDevice);
            }
        }
    }

    public void inquiryCompleted(int discType) {
        synchronized (lock) {
            inquiryDone = true;
            inquiryCode = discType;
            lock.notifyAll();
        }
    }

    public void servicesDiscovered(int transID, ServiceRecord[] servRecord) {
        synchronized (lock) {
            for (int i = 0; i < servRecord.length && foundUrl == null; i++) {
                String u = servRecord[i].getConnectionURL(ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
                if (u != null) {
                    foundUrl = u;
                }
            }
        }
    }

    public void serviceSearchCompleted(int transID, int respCode) {
        synchronized (lock) {
            searchCode = respCode;
            searchDone = true;
            lock.notifyAll();
        }
    }
}
