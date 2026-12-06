package uz.pult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Vector;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.Gauge;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.StringItem;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreException;

/** NokiaPult - kompyuter/telefonni Nokia orqali boshqarish pulti. */
public final class PultMIDlet extends MIDlet implements CommandListener {

    private static final String STORE = "pult";
    private static final int TASK_PING = 1;
    private static final int TASK_LIST = 2;
    private static final int TASK_RUN = 3;

    private Display display;

    private final Command cmdExit = new Command("Chiqish", Command.EXIT, 9);
    private final Command cmdRefresh = new Command("Yangilash", Command.SCREEN, 2);
    private final Command cmdSettings = new Command("Sozlamalar", Command.SCREEN, 3);
    private final Command cmdRun = new Command("Bajarish", Command.ITEM, 1);
    private final Command cmdSave = new Command("Saqlash", Command.OK, 1);
    private final Command cmdPing = new Command("Tekshirish", Command.SCREEN, 2);
    private final Command cmdBack = new Command("Orqaga", Command.BACK, 5);
    private final Command cmdSend = new Command("Yuborish", Command.OK, 1);
    private final Command cmdAgain = new Command("Qayta", Command.SCREEN, 2);
    private final Command cmdCancel = new Command("Bekor", Command.CANCEL, 5);

    private List mainList;
    private Form settingsForm;
    private TextField tfUrl;
    private TextField tfPin;
    private TextBox argBox;
    private Form waitForm;
    private StringItem waitText;
    private Form resultForm;
    private StringItem resultText;

    private String baseUrl;
    private String pin = "";
    private Vector commands = new Vector();
    private String[] pendingCmd;
    private String pendingArg = "";
    private String[] lastCmd;
    private String lastArg = "";

    /** Har bir so'rov raqami: eskirgan javoblarni e'tiborsiz qoldirish uchun. */
    private int requestSeq;
    private boolean started;

    protected void startApp() {
        if (started) {
            return;
        }
        started = true;
        display = Display.getDisplay(this);
        buildUi();
        loadSettings();
        if (baseUrl == null || pin.length() == 0) {
            showSettings();
        } else {
            display.setCurrent(mainList);
            startTask(TASK_LIST, null, "");
        }
    }

    protected void pauseApp() {
    }

    protected void destroyApp(boolean unconditional) {
    }

    // ---------------- UI ----------------

    private void buildUi() {
        mainList = new List("NokiaPult", List.IMPLICIT);
        mainList.setSelectCommand(cmdRun);
        mainList.addCommand(cmdRefresh);
        mainList.addCommand(cmdSettings);
        mainList.addCommand(cmdExit);
        mainList.setCommandListener(this);

        settingsForm = new Form("Sozlamalar");
        tfUrl = new TextField("Server manzili", "", 120, TextField.URL);
        tfPin = new TextField("PIN", "", 32, TextField.ANY | TextField.PASSWORD);
        settingsForm.append(tfUrl);
        settingsForm.append(tfPin);
        settingsForm.append(new StringItem(null,
                "Masalan: abc.ngrok-free.app yoki 1.2.3.4:8080 (http:// shart emas)"));
        settingsForm.addCommand(cmdSave);
        settingsForm.addCommand(cmdPing);
        settingsForm.addCommand(cmdExit);
        settingsForm.setCommandListener(this);

        argBox = new TextBox("Argument", "", 100, TextField.ANY);
        argBox.addCommand(cmdSend);
        argBox.addCommand(cmdBack);
        argBox.setCommandListener(this);

        waitForm = new Form("Kuting...");
        waitText = new StringItem(null, "");
        waitForm.append(waitText);
        waitForm.append(new Gauge(null, false, Gauge.INDEFINITE, Gauge.CONTINUOUS_RUNNING));
        waitForm.addCommand(cmdCancel);
        waitForm.setCommandListener(this);

        resultForm = new Form("Natija");
        resultText = new StringItem(null, "");
        resultForm.append(resultText);
        resultForm.addCommand(cmdBack);
        resultForm.addCommand(cmdAgain);
        resultForm.setCommandListener(this);
    }

    private void showSettings() {
        tfUrl.setString(baseUrl == null ? "" : baseUrl);
        tfPin.setString(pin);
        if (baseUrl != null) {
            settingsForm.addCommand(cmdBack);
        }
        display.setCurrent(settingsForm);
    }

    private void fillList() {
        mainList.deleteAll();
        for (int i = 0; i < commands.size(); i++) {
            String[] c = (String[]) commands.elementAt(i);
            if ("1".equals(c[2])) {
                mainList.append(new StringBuffer(c[1]).append(" ...").toString(), null);
            } else {
                mainList.append(c[1], null);
            }
        }
        if (commands.size() == 0) {
            mainList.setTitle("NokiaPult (bo'sh)");
        } else {
            mainList.setTitle("NokiaPult");
        }
    }

    private void showError(String text, Displayable next) {
        Alert a = new Alert("Xato", text, null, AlertType.ERROR);
        a.setTimeout(Alert.FOREVER);
        display.setCurrent(a, next);
    }

    private void showInfo(String text, Displayable next) {
        Alert a = new Alert("Tayyor", text, null, AlertType.CONFIRMATION);
        a.setTimeout(2500);
        display.setCurrent(a, next);
    }

    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            notifyDestroyed();
        } else if (d == mainList) {
            if (c == cmdRun || c == List.SELECT_COMMAND) {
                int i = mainList.getSelectedIndex();
                if (i >= 0 && i < commands.size()) {
                    onCommandChosen((String[]) commands.elementAt(i));
                }
            } else if (c == cmdRefresh) {
                startTask(TASK_LIST, null, "");
            } else if (c == cmdSettings) {
                showSettings();
            }
        } else if (d == settingsForm) {
            if (c == cmdSave || c == cmdPing) {
                String u = PultCore.normalizeBase(tfUrl.getString());
                String p = tfPin.getString().trim();
                if (u == null) {
                    showError("Server manzilini kiriting", settingsForm);
                    return;
                }
                if (p.length() < 4) {
                    showError("PIN kamida 4 belgi", settingsForm);
                    return;
                }
                baseUrl = u;
                pin = p;
                saveSettings();
                settingsForm.addCommand(cmdBack);
                if (c == cmdPing) {
                    startTask(TASK_PING, null, "");
                } else {
                    display.setCurrent(mainList);
                    startTask(TASK_LIST, null, "");
                }
            } else if (c == cmdBack) {
                display.setCurrent(mainList);
            }
        } else if (d == argBox) {
            if (c == cmdSend) {
                String a = argBox.getString().trim();
                if (!PultCore.isArgValid(a)) {
                    showError("Faqat lotin harf, raqam, bo'sh joy va . , : + ' - _ mumkin (100 tagacha)", argBox);
                    return;
                }
                startTask(TASK_RUN, pendingCmd, a);
            } else {
                display.setCurrent(mainList);
            }
        } else if (d == waitForm) {
            requestSeq++; // javob kelsa ham e'tiborsiz qoldiriladi
            display.setCurrent(mainList);
        } else if (d == resultForm) {
            if (c == cmdAgain && lastCmd != null) {
                startTask(TASK_RUN, lastCmd, lastArg);
            } else {
                display.setCurrent(mainList);
            }
        }
    }

    private void onCommandChosen(String[] cmd) {
        if ("1".equals(cmd[2])) {
            pendingCmd = cmd;
            argBox.setTitle(cmd[1]);
            argBox.setString(pendingArg);
            display.setCurrent(argBox);
        } else {
            startTask(TASK_RUN, cmd, "");
        }
    }

    // ---------------- tarmoq ----------------

    private void startTask(final int kind, final String[] cmd, final String arg) {
        if (baseUrl == null) {
            showSettings();
            return;
        }
        requestSeq++;
        final int seq = requestSeq;
        final String base = baseUrl;
        final String key = pin;
        if (kind == TASK_RUN) {
            pendingArg = arg;
            waitText.setText(new StringBuffer(cmd[1]).append("\nyuborilmoqda...").toString());
        } else if (kind == TASK_LIST) {
            waitText.setText("Buyruqlar ro'yxati olinmoqda...");
        } else {
            waitText.setText(new StringBuffer("Ulanmoqda:\n").append(base).toString());
        }
        display.setCurrent(waitForm);
        new Thread(new Runnable() {
            public void run() {
                String result;
                String err = null;
                try {
                    result = doTask(kind, base, key, cmd, arg);
                } catch (SecurityException e) {
                    result = null;
                    err = "Internetga ruxsat berilmadi. Ilova sozlamalarida tarmoqqa ruxsat bering.";
                } catch (IOException e) {
                    result = null;
                    err = new StringBuffer("Ulanib bo'lmadi: ").append(String.valueOf(e.getMessage()))
                            .append("\nKompyuter, server va ngrok yoqilganini tekshiring.").toString();
                } catch (RuntimeException e) {
                    result = null;
                    err = new StringBuffer("Kutilmagan xato: ").append(e.toString()).toString();
                }
                if (seq != requestSeq) {
                    return; // foydalanuvchi bekor qildi
                }
                onTaskDone(kind, cmd, arg, result, err);
            }
        }).start();
    }

    /** Fon oqimida ishlaydi. Server javobini qaytaradi. */
    private String doTask(int kind, String base, String key, String[] cmd, String arg) throws IOException {
        if (kind == TASK_PING) {
            return Net.get(new StringBuffer(base).append("/api/ping").toString());
        }
        String nb = Net.get(new StringBuffer(base).append("/api/nonce").toString());
        String nonce = PultCore.parseNonce(nb);
        if (nonce == null) {
            return nb;
        }
        if (kind == TASK_LIST) {
            String sig = PultCore.sign(key, nonce, "list", "");
            return Net.get(PultCore.listUrl(base, nonce, sig));
        }
        String sig = PultCore.sign(key, nonce, cmd[0], arg);
        return Net.get(PultCore.runUrl(base, cmd[0], arg, nonce, sig));
    }

    private void onTaskDone(int kind, String[] cmd, String arg, String body, String err) {
        if (err != null) {
            showError(err, kind == TASK_PING ? (Displayable) settingsForm : (Displayable) mainList);
            return;
        }
        if (body != null && body.trim().startsWith("<")) {
            showError("Server o'rniga HTML sahifa keldi. Manzil to'g'rimi? (ngrok ogohlantirish sahifasi bo'lishi mumkin)",
                    kind == TASK_PING ? (Displayable) settingsForm : (Displayable) mainList);
            return;
        }
        if (kind == TASK_PING) {
            if (PultCore.isOk(body)) {
                showInfo(new StringBuffer("Server topildi:\n").append(body.trim()).toString(), mainList);
                startTaskLater();
            } else {
                showError(PultCore.errorText(body), settingsForm);
            }
        } else if (kind == TASK_LIST) {
            Vector v = PultCore.parseList(body);
            if (v == null) {
                showError(PultCore.errorText(body), mainList);
                return;
            }
            commands = v;
            saveList(body);
            fillList();
            display.setCurrent(mainList);
        } else {
            lastCmd = cmd;
            lastArg = arg;
            resultForm.setTitle(cmd[1]);
            if (PultCore.isOk(body)) {
                String t = PultCore.okPayload(body);
                resultText.setText(t.length() == 0 ? "Bajarildi." : t);
            } else {
                resultText.setText(new StringBuffer("XATO: ").append(PultCore.errorText(body)).toString());
            }
            display.setCurrent(resultForm);
        }
    }

    /** Ping muvaffaqiyatli bo'lsa ro'yxatni ham yuklaymiz (alert ko'rinib turganda). */
    private void startTaskLater() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(2600);
                } catch (InterruptedException ignored) {
                    // davom etamiz
                }
                startTask(TASK_LIST, null, "");
            }
        }).start();
    }

    // ---------------- saqlash (RMS) ----------------

    private void loadSettings() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE, true);
            if (rs.getNumRecords() >= 1) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(rs.getRecord(1)));
                String u = in.readUTF();
                pin = in.readUTF();
                baseUrl = PultCore.normalizeBase(u);
            }
            if (rs.getNumRecords() >= 2) {
                byte[] b = rs.getRecord(2);
                if (b != null) {
                    Vector v = PultCore.parseList(PultCore.fromUtf8(b, b.length));
                    if (v != null) {
                        commands = v;
                        fillList();
                    }
                }
            }
        } catch (RecordStoreException e) {
            baseUrl = null;
        } catch (IOException e) {
            baseUrl = null;
        } finally {
            closeQuietly(rs);
        }
    }

    private void saveSettings() {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bos);
            out.writeUTF(baseUrl);
            out.writeUTF(pin);
            putRecord(1, bos.toByteArray());
        } catch (IOException e) {
            showError("Sozlamani saqlab bo'lmadi", settingsForm);
        }
    }

    private void saveList(String body) {
        putRecord(2, PultCore.utf8(body));
    }

    private void putRecord(int id, byte[] data) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE, true);
            while (rs.getNumRecords() < id) {
                rs.addRecord(new byte[0], 0, 0);
            }
            rs.setRecord(id, data, 0, data.length);
        } catch (RecordStoreException e) {
            // xotira to'la bo'lsa - saqlanmaydi, ilova ishlashda davom etadi
        } finally {
            closeQuietly(rs);
        }
    }

    private static void closeQuietly(RecordStore rs) {
        if (rs != null) {
            try {
                rs.closeRecordStore();
            } catch (RecordStoreException ignored) {
                // muhim emas
            }
        }
    }
}
