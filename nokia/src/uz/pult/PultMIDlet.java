package uz.pult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Vector;

import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.ChoiceGroup;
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

/** NokiaPult - kompyuter/telefonni Nokia orqali boshqarish pulti (Internet, Bluetooth, SMS). */
public final class PultMIDlet extends MIDlet implements CommandListener {

    private static final String STORE = "pult";
    static final int MODE_NET = 0;
    static final int MODE_BT = 1;
    static final int MODE_SMS = 2;

    private static final int TASK_PING = 1;
    private static final int TASK_LIST = 2;
    private static final int TASK_RUN = 3;
    private static final int TASK_DEVICES = 4;
    private static final int TASK_INQUIRY = 5;
    private static final int TASK_SCREEN = 6;

    private static final String[] MODE_NAMES = {"Internet", "Bluetooth", "SMS"};
    private static final String[] MODE_TAGS = {"NET", "BT", "SMS"};

    private Display display;

    private final Command cmdExit = new Command("Chiqish", Command.EXIT, 9);
    private final Command cmdRefresh = new Command("Yangilash", Command.SCREEN, 2);
    private final Command cmdSettings = new Command("Sozlamalar", Command.SCREEN, 3);
    private final Command cmdManual = new Command("Qo'lda buyruq", Command.SCREEN, 4);
    private final Command cmdRun = new Command("Bajarish", Command.ITEM, 1);
    private final Command cmdSave = new Command("Saqlash", Command.OK, 1);
    private final Command cmdPing = new Command("Tekshirish", Command.SCREEN, 2);
    private final Command cmdPickBt = new Command("Bluetooth qurilma", Command.SCREEN, 3);
    private final Command cmdBack = new Command("Orqaga", Command.BACK, 5);
    private final Command cmdSend = new Command("Yuborish", Command.OK, 1);
    private final Command cmdAgain = new Command("Qayta", Command.SCREEN, 2);
    private final Command cmdCancel = new Command("Bekor", Command.CANCEL, 5);
    private final Command cmdSearch = new Command("Qidirish", Command.SCREEN, 2);
    private final Command cmdChoose = new Command("Tanlash", Command.ITEM, 1);
    private final Command cmdScreen = new Command("Ekran (Redmi)", Command.SCREEN, 1);
    private final Command cmdTap = new Command("Bosish", Command.ITEM, 1);
    private final Command cmdScrRefresh = new Command("Yangilash", Command.SCREEN, 2);
    private final Command cmdScrBack = new Command("Orqaga (telefon)", Command.SCREEN, 3);
    private final Command cmdScrHome = new Command("Bosh ekran", Command.SCREEN, 4);
    private final Command cmdScrUp = new Command("Surish yuqoriga", Command.SCREEN, 5);
    private final Command cmdScrDown = new Command("Surish pastga", Command.SCREEN, 6);
    private final Command cmdScrType = new Command("Matn yozish", Command.SCREEN, 7);
    private final Command cmdPult = new Command("Pult", Command.BACK, 9);

    private List mainList;
    private Form settingsForm;
    private ChoiceGroup cgMode;
    private TextField tfUrl;
    private TextField tfPin;
    private StringItem siBt;
    private TextField tfSms;
    private TextBox argBox;
    private TextBox manualBox;
    private Form waitForm;
    private StringItem waitText;
    private Form resultForm;
    private StringItem resultText;
    private List btList;
    private List screenList;
    private TextBox typeBox;
    private boolean screenShown;

    private int mode = MODE_NET;
    private String baseUrl;
    private String pin = "";
    private String btAddr = "";
    private String btName = "";
    private String smsNumber = "";
    private int smsCounter;

    private Vector commands = new Vector();
    private Vector btDevices = new Vector();
    private String[] pendingCmd;
    private String pendingArg = "";
    private String[] lastCmd;
    private String lastArg = "";

    private BtApi bt;
    private SmsApi sms;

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
        if (!isConfigured()) {
            showSettings();
        } else {
            display.setCurrent(mainList);
            if (mode != MODE_SMS) {
                startTask(TASK_LIST, null, "");
            }
        }
    }

    protected void pauseApp() {
    }

    protected void destroyApp(boolean unconditional) {
        if (bt != null) {
            bt.close();
        }
    }

    private boolean isConfigured() {
        if (pin.length() < 4) {
            return false;
        }
        if (mode == MODE_NET) {
            return baseUrl != null;
        }
        if (mode == MODE_BT) {
            return btAddr.length() > 0;
        }
        return PultCore.isPhoneValid(smsNumber);
    }

    // ---------------- UI ----------------

    private void buildUi() {
        mainList = new List("NokiaPult", List.IMPLICIT);
        mainList.setSelectCommand(cmdRun);
        mainList.addCommand(cmdRefresh);
        mainList.addCommand(cmdSettings);
        mainList.addCommand(cmdManual);
        mainList.addCommand(cmdScreen);
        mainList.addCommand(cmdExit);
        mainList.setCommandListener(this);

        settingsForm = new Form("Sozlamalar");
        cgMode = new ChoiceGroup("Ulanish turi", ChoiceGroup.EXCLUSIVE);
        for (int i = 0; i < MODE_NAMES.length; i++) {
            cgMode.append(MODE_NAMES[i], null);
        }
        tfUrl = new TextField("Server manzili (Internet)", "", 120, TextField.URL);
        tfPin = new TextField("PIN", "", 32, TextField.ANY | TextField.PASSWORD);
        siBt = new StringItem("Bluetooth qurilma", "tanlanmagan");
        tfSms = new TextField("Telefon raqami (SMS)", "", 16, TextField.PHONENUMBER);
        settingsForm.append(cgMode);
        settingsForm.append(tfUrl);
        settingsForm.append(tfPin);
        settingsForm.append(siBt);
        settingsForm.append(tfSms);
        settingsForm.append(new StringItem(null,
                "Internet: abc.ngrok-free.dev. Bluetooth: Variantlar > Bluetooth qurilma. SMS: Redmi raqami."));
        settingsForm.addCommand(cmdSave);
        settingsForm.addCommand(cmdPing);
        settingsForm.addCommand(cmdPickBt);
        settingsForm.addCommand(cmdExit);
        settingsForm.setCommandListener(this);

        argBox = new TextBox("Argument", "", 100, TextField.ANY);
        argBox.addCommand(cmdSend);
        argBox.addCommand(cmdBack);
        argBox.setCommandListener(this);

        manualBox = new TextBox("Buyruq [argument]", "", 140, TextField.ANY);
        manualBox.addCommand(cmdSend);
        manualBox.addCommand(cmdBack);
        manualBox.setCommandListener(this);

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

        screenList = new List("Redmi ekrani", List.IMPLICIT);
        screenList.setSelectCommand(cmdTap);
        screenList.addCommand(cmdScrRefresh);
        screenList.addCommand(cmdScrBack);
        screenList.addCommand(cmdScrHome);
        screenList.addCommand(cmdScrUp);
        screenList.addCommand(cmdScrDown);
        screenList.addCommand(cmdScrType);
        screenList.addCommand(cmdPult);
        screenList.setCommandListener(this);

        typeBox = new TextBox("Matn yozish", "", 100, TextField.ANY);
        typeBox.addCommand(cmdSend);
        typeBox.addCommand(cmdBack);
        typeBox.setCommandListener(this);

        btList = new List("Bluetooth qurilmalar", List.IMPLICIT);
        btList.setSelectCommand(cmdChoose);
        btList.addCommand(cmdSearch);
        btList.addCommand(cmdBack);
        btList.setCommandListener(this);
    }

    private void showSettings() {
        cgMode.setSelectedIndex(mode, true);
        tfUrl.setString(baseUrl == null ? "" : baseUrl);
        tfPin.setString(pin);
        siBt.setText(btAddr.length() == 0 ? "tanlanmagan" : btName);
        tfSms.setString(smsNumber);
        if (isConfigured()) {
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
        StringBuffer t = new StringBuffer("NokiaPult [").append(MODE_TAGS[mode]).append(']');
        if (commands.size() == 0) {
            t.append(" bo'sh");
        }
        mainList.setTitle(t.toString());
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
            destroyApp(true);
            notifyDestroyed();
        } else if (d == mainList) {
            onMainCommand(c);
        } else if (d == settingsForm) {
            onSettingsCommand(c);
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
        } else if (d == manualBox) {
            if (c == cmdSend) {
                onManualSend();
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
        } else if (d == screenList) {
            onScreenCommand(c);
        } else if (d == typeBox) {
            if (c == cmdSend) {
                String t = typeBox.getString().trim();
                if (!PultCore.isArgValid(t) || t.length() == 0) {
                    showError("Faqat lotin harf, raqam, bo'sh joy va . , : + ' - _ mumkin", typeBox);
                    return;
                }
                screenTask("yozish", t);
            } else {
                display.setCurrent(screenList);
            }
        } else if (d == btList) {
            if (c == cmdChoose || c == List.SELECT_COMMAND) {
                int i = btList.getSelectedIndex();
                if (i >= 0 && i < btDevices.size()) {
                    String[] dev = (String[]) btDevices.elementAt(i);
                    btName = dev[0];
                    btAddr = dev[1];
                    siBt.setText(btName);
                    cgMode.setSelectedIndex(MODE_BT, true);
                }
                display.setCurrent(settingsForm);
            } else if (c == cmdSearch) {
                startTask(TASK_INQUIRY, null, "");
            } else {
                display.setCurrent(settingsForm);
            }
        }
    }

    private void onMainCommand(Command c) {
        if (c == cmdRun || c == List.SELECT_COMMAND) {
            int i = mainList.getSelectedIndex();
            if (i >= 0 && i < commands.size()) {
                onCommandChosen((String[]) commands.elementAt(i));
            }
        } else if (c == cmdRefresh) {
            if (mode == MODE_SMS) {
                showError("SMS rejimida ro'yxat olinmaydi. Ro'yxatni bir marta Internet yoki Bluetooth orqali yangilang "
                        + "yoki 'Qo'lda buyruq' dan foydalaning.", mainList);
            } else {
                startTask(TASK_LIST, null, "");
            }
        } else if (c == cmdSettings) {
            showSettings();
        } else if (c == cmdManual) {
            display.setCurrent(manualBox);
        } else if (c == cmdScreen) {
            if (mode == MODE_SMS) {
                showError("Ekran rejimi faqat Internet yoki Bluetooth orqali ishlaydi", mainList);
            } else {
                screenShown = false;
                screenTask("ekran", "");
            }
        }
    }

    private void onScreenCommand(Command c) {
        if (c == cmdTap || c == List.SELECT_COMMAND) {
            int i = screenList.getSelectedIndex();
            if (i >= 0) {
                screenTask("bos", String.valueOf(i + 1));
            }
        } else if (c == cmdScrRefresh) {
            screenTask("ekran", "");
        } else if (c == cmdScrBack) {
            screenTask("orqaga", "");
        } else if (c == cmdScrHome) {
            screenTask("uy", "");
        } else if (c == cmdScrUp) {
            screenTask("surish", "yuqori");
        } else if (c == cmdScrDown) {
            screenTask("surish", "past");
        } else if (c == cmdScrType) {
            typeBox.setString("");
            display.setCurrent(typeBox);
        } else if (c == cmdPult) {
            display.setCurrent(mainList);
        }
    }

    private void screenTask(String id, String arg) {
        startTask(TASK_SCREEN, new String[] {id, id, arg.length() > 0 ? "1" : "0"}, arg);
    }

    private void showScreen(String body) {
        String payload = PultCore.okPayload(body);
        Vector items = PultCore.screenItems(payload);
        Vector info = PultCore.screenInfo(payload);
        screenList.deleteAll();
        for (int i = 0; i < items.size(); i++) {
            screenList.append((String) items.elementAt(i), null);
        }
        String title = info.size() > 0 ? (String) info.elementAt(info.size() - 1) : "Redmi ekrani";
        if (title.length() > 28) {
            title = title.substring(0, 28);
        }
        screenList.setTitle(title);
        screenShown = true;
        if (items.size() == 0) {
            StringBuffer sb = new StringBuffer();
            for (int i = 0; i < info.size(); i++) {
                if (i > 0) {
                    sb.append('\n');
                }
                sb.append((String) info.elementAt(i));
            }
            showInfo(sb.length() == 0 ? "Ekranda matn yo'q" : sb.toString(), screenList);
        } else {
            display.setCurrent(screenList);
        }
    }

    private void onSettingsCommand(Command c) {
        if (c == cmdPickBt) {
            if (getBt() == null) {
                showError("Bu telefonda Java Bluetooth (JSR-82) yo'q.", settingsForm);
                return;
            }
            startTask(TASK_DEVICES, null, "");
        } else if (c == cmdSave || c == cmdPing) {
            int m = cgMode.getSelectedIndex();
            String u = PultCore.normalizeBase(tfUrl.getString());
            String p = tfPin.getString().trim();
            String s = tfSms.getString().trim();
            if (p.length() < 4) {
                showError("PIN kamida 4 belgi", settingsForm);
                return;
            }
            if (m == MODE_NET && u == null) {
                showError("Server manzilini kiriting", settingsForm);
                return;
            }
            if (m == MODE_BT && btAddr.length() == 0) {
                showError("Avval Variantlar > Bluetooth qurilma dan Redmi ni tanlang", settingsForm);
                return;
            }
            if (m == MODE_SMS && !PultCore.isPhoneValid(s)) {
                showError("Telefon raqamini to'g'ri kiriting, masalan +998901234567", settingsForm);
                return;
            }
            mode = m;
            baseUrl = u;
            pin = p;
            smsNumber = s;
            saveSettings();
            settingsForm.addCommand(cmdBack);
            fillList();
            if (c == cmdPing) {
                startTask(TASK_PING, null, "");
            } else {
                display.setCurrent(mainList);
                if (mode != MODE_SMS) {
                    startTask(TASK_LIST, null, "");
                }
            }
        } else if (c == cmdBack) {
            display.setCurrent(mainList);
        }
    }

    private void onManualSend() {
        String t = manualBox.getString().trim();
        int sp = t.indexOf(' ');
        String id = sp < 0 ? t : t.substring(0, sp);
        String arg = sp < 0 ? "" : t.substring(sp + 1).trim();
        if (!PultCore.isIdValid(id)) {
            showError("Buyruq nomi: lotin harf, raqam, _ - (masalan: holat)", manualBox);
            return;
        }
        if (!PultCore.isArgValid(arg)) {
            showError("Argumentda ruxsat etilmagan belgi bor", manualBox);
            return;
        }
        startTask(TASK_RUN, new String[] {id, id, arg.length() > 0 ? "1" : "0"}, arg);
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

    // ---------------- ixtiyoriy API lar (lazy) ----------------

    private BtApi getBt() {
        if (bt == null) {
            try {
                bt = (BtApi) Class.forName("uz.pult.BtLink").newInstance();
            } catch (Throwable e) {
                bt = null;
            }
        }
        return bt;
    }

    private SmsApi getSms() {
        if (sms == null) {
            try {
                sms = (SmsApi) Class.forName("uz.pult.SmsSender").newInstance();
            } catch (Throwable e) {
                sms = null;
            }
        }
        return sms;
    }

    // ---------------- fon vazifalari ----------------

    private void startTask(final int kind, final String[] cmd, final String arg) {
        requestSeq++;
        final int seq = requestSeq;
        if (kind == TASK_SCREEN) {
            waitText.setText(new StringBuffer("Redmi: ").append(cmd[0]).append(arg.length() > 0 ? " " : "")
                    .append(arg).append("...").toString());
        } else if (kind == TASK_RUN) {
            pendingArg = arg;
            waitText.setText(new StringBuffer(cmd[1]).append("\nyuborilmoqda (").append(MODE_NAMES[mode])
                    .append(")...").toString());
        } else if (kind == TASK_LIST) {
            waitText.setText("Buyruqlar ro'yxati olinmoqda...");
        } else if (kind == TASK_DEVICES) {
            waitText.setText("Bluetooth qurilmalar...");
        } else if (kind == TASK_INQUIRY) {
            waitText.setText("Atrofdagi qurilmalar qidirilmoqda (10-30 s)...");
        } else {
            waitText.setText(new StringBuffer("Tekshirilmoqda: ").append(MODE_NAMES[mode]).toString());
        }
        display.setCurrent(waitForm);
        new Thread(new Runnable() {
            public void run() {
                String result = null;
                String err = null;
                try {
                    result = doTask(kind, cmd, arg);
                } catch (SecurityException e) {
                    err = "Ruxsat berilmadi. Ilova ruxsatlarida (Tarmoq / Ulanish / Xabarlar) ruxsat bering.";
                } catch (IOException e) {
                    err = new StringBuffer("Ulanib bo'lmadi: ").append(String.valueOf(e.getMessage()))
                            .append(hint()).toString();
                } catch (RuntimeException e) {
                    err = new StringBuffer("Kutilmagan xato: ").append(e.toString()).toString();
                } finally {
                    if (bt != null) {
                        bt.close();
                    }
                }
                if (seq != requestSeq) {
                    return; // foydalanuvchi bekor qildi
                }
                onTaskDone(kind, cmd, arg, result, err);
            }
        }).start();
    }

    private String hint() {
        if (mode == MODE_BT) {
            return "\nRedmi da Bluetooth va PultKoprik yoqilganini tekshiring.";
        }
        if (mode == MODE_SMS) {
            return "\nBalans va raqamni tekshiring.";
        }
        return "\nInternet, server va ngrok yoqilganini tekshiring.";
    }

    private Transport transport() throws IOException {
        if (mode == MODE_BT) {
            BtApi b = getBt();
            if (b == null) {
                throw new IOException("Bu telefonda Java Bluetooth (JSR-82) yo'q");
            }
            b.setTarget(btAddr);
            return b;
        }
        return new HttpTransport(baseUrl);
    }

    /** Fon oqimida ishlaydi. Server javobini (yoki SMS holatini) qaytaradi. */
    private String doTask(int kind, String[] cmd, String arg) throws IOException {
        if (kind == TASK_DEVICES || kind == TASK_INQUIRY) {
            BtApi b = getBt();
            if (b == null) {
                throw new IOException("Bu telefonda Java Bluetooth (JSR-82) yo'q");
            }
            btDevices = b.devices(kind == TASK_INQUIRY);
            return "OK";
        }
        if (mode == MODE_SMS) {
            return doSms(kind, cmd, arg);
        }
        Transport t = transport();
        if (kind == TASK_PING) {
            return t.get("/api/ping");
        }
        String nonce = PultCore.parseNonce(t.get("/api/nonce"));
        if (nonce == null) {
            throw new IOException("Server kod (nonce) bermadi");
        }
        if (kind == TASK_LIST) {
            String sig = PultCore.sign(pin, nonce, "list", "");
            return t.get(PultCore.listUrl("", nonce, sig));
        }
        String sig = PultCore.sign(pin, nonce, cmd[0], arg);
        return t.get(PultCore.runUrl("", cmd[0], arg, nonce, sig));
    }

    private String doSms(int kind, String[] cmd, String arg) throws IOException {
        SmsApi s = getSms();
        if (s == null) {
            throw new IOException("Bu telefonda Java SMS (JSR-120) yo'q");
        }
        if (kind == TASK_LIST) {
            return "ERR SMS rejimida ro'yxat olinmaydi";
        }
        String id = kind == TASK_PING ? "ping" : cmd[0];
        String a = kind == TASK_PING ? "" : arg;
        int ctr = smsCounter + 1;
        s.send(smsNumber, PultCore.smsText(pin, ctr, id, a));
        smsCounter = ctr;
        saveCounter();
        return new StringBuffer("OK\nSMS yuborildi (#").append(ctr)
                .append(").\nJavob SMS bo'lib keladi.").toString();
    }

    private void onTaskDone(int kind, String[] cmd, String arg, String body, String err) {
        Displayable back = (kind == TASK_PING || kind == TASK_DEVICES) ? (Displayable) settingsForm
                : (kind == TASK_INQUIRY ? (Displayable) btList
                : (kind == TASK_SCREEN && screenShown ? (Displayable) screenList : (Displayable) mainList));
        if (err != null) {
            showError(err, back);
            return;
        }
        if (kind == TASK_DEVICES || kind == TASK_INQUIRY) {
            btList.deleteAll();
            for (int i = 0; i < btDevices.size(); i++) {
                btList.append(((String[]) btDevices.elementAt(i))[0], null);
            }
            if (btDevices.size() == 0) {
                showError("Qurilma yo'q. Avval Nokia va Redmi ni Bluetooth orqali bog'lang (juftlang) yoki 'Qidirish' ni bosing.",
                        btList);
            } else {
                display.setCurrent(btList);
            }
            return;
        }
        if (body != null && body.trim().startsWith("<")) {
            showError("Server o'rniga HTML sahifa keldi. Manzil to'g'rimi? (ngrok ogohlantirish sahifasi bo'lishi mumkin)",
                    back);
            return;
        }
        if (kind == TASK_SCREEN) {
            if (PultCore.isOk(body)) {
                showScreen(body);
            } else {
                showError(PultCore.errorText(body), back);
            }
            return;
        }
        if (kind == TASK_PING) {
            if (PultCore.isOk(body)) {
                String t = mode == MODE_SMS ? PultCore.okPayload(body) : body.trim();
                showInfo(new StringBuffer("Ulanish bor:\n").append(t).toString(), mainList);
                if (mode != MODE_SMS) {
                    startTaskLater();
                }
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
    // 1: sozlamalar, 2: oxirgi ro'yxat, 3: SMS hisoblagichi

    private void loadSettings() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(STORE, true);
            if (rs.getNumRecords() >= 1) {
                byte[] b = rs.getRecord(1);
                if (b != null) {
                    readSettings(b);
                }
            }
            if (rs.getNumRecords() >= 2) {
                byte[] b = rs.getRecord(2);
                if (b != null) {
                    Vector v = PultCore.parseList(PultCore.fromUtf8(b, b.length));
                    if (v != null) {
                        commands = v;
                    }
                }
            }
            if (rs.getNumRecords() >= 3) {
                byte[] b = rs.getRecord(3);
                if (b != null && b.length == 4) {
                    smsCounter = ((b[0] & 0xff) << 24) | ((b[1] & 0xff) << 16) | ((b[2] & 0xff) << 8) | (b[3] & 0xff);
                }
            }
        } catch (RecordStoreException e) {
            baseUrl = null;
        } finally {
            closeQuietly(rs);
        }
        fillList();
    }

    private void readSettings(byte[] b) {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(b));
        try {
            String u = in.readUTF();
            pin = in.readUTF();
            baseUrl = PultCore.normalizeBase(u);
            // v1.1 maydonlari (v1.0 da yo'q - EOF bo'lsa standart qiymatlar qoladi)
            int m = in.readInt();
            mode = (m >= MODE_NET && m <= MODE_SMS) ? m : MODE_NET;
            btAddr = in.readUTF();
            btName = in.readUTF();
            smsNumber = in.readUTF();
        } catch (IOException e) {
            // eski format yoki buzilgan - o'qilgan qismi qoladi
        }
    }

    private void saveSettings() {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bos);
            out.writeUTF(baseUrl == null ? "" : baseUrl);
            out.writeUTF(pin);
            out.writeInt(mode);
            out.writeUTF(btAddr);
            out.writeUTF(btName);
            out.writeUTF(smsNumber);
            putRecord(1, bos.toByteArray());
        } catch (IOException e) {
            showError("Sozlamani saqlab bo'lmadi", settingsForm);
        }
    }

    private void saveCounter() {
        int v = smsCounter;
        putRecord(3, new byte[] {(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v});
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
