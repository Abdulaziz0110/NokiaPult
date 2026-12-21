package uz.pult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Hashtable;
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
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.StringItem;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreException;

/** NokiaPult - Redmi va kompyuterni Nokia orqali boshqarish pulti (Internet, Bluetooth, SMS). */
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
    private static final int TASK_IMAGE = 7;
    private static final int TASK_AI = 8;
    private static final int TASK_NOTIF = 9;

    /** Maxsus oynali buyruqlar (server ro'yxatida bo'lsa ishlatiladi). */
    static final String ID_SCREEN = "ekran";
    static final String ID_IMAGE = "ekran_rasm";
    static final String ID_AI = "ai";
    static final String ID_AI_RESET = "ai_yangi";
    static final String ID_NOTIF = "xabarlar";
    static final String ID_NOTIF_OPEN = "xabar_och";
    static final String ID_NOTIF_REPLY = "xabar_javob";

    private static final String[] MODE_NAMES = {"Internet", "Bluetooth", "SMS"};
    private static final String[] MODE_TAGS = {"NET", "BT", "SMS"};
    private static final String OTHER = "\u270e Boshqa (yozish)...";

    private Display display;

    private final Command cmdExit = new Command("Chiqish", Command.EXIT, 9);
    private final Command cmdRefresh = new Command("Yangilash", Command.SCREEN, 2);
    private final Command cmdSettings = new Command("Sozlamalar", Command.SCREEN, 3);
    private final Command cmdManual = new Command("Qo'lda buyruq", Command.SCREEN, 4);
    private final Command cmdOpen = new Command("Ochish", Command.ITEM, 1);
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
    private final Command cmdTap = new Command("Bosish", Command.ITEM, 1);
    private final Command cmdScrRefresh = new Command("Yangilash", Command.SCREEN, 2);
    private final Command cmdScrBack = new Command("Orqaga (telefon)", Command.SCREEN, 3);
    private final Command cmdScrHome = new Command("Bosh ekran", Command.SCREEN, 4);
    private final Command cmdScrUp = new Command("Surish yuqoriga", Command.SCREEN, 5);
    private final Command cmdScrDown = new Command("Surish pastga", Command.SCREEN, 6);
    private final Command cmdScrType = new Command("Matn yozish", Command.SCREEN, 7);
    private final Command cmdScrImage = new Command("Ekran rasmi", Command.SCREEN, 8);
    private final Command cmdPult = new Command("Pult", Command.BACK, 9);
    private final Command cmdAsk = new Command("Savol", Command.OK, 1);
    private final Command cmdAiNew = new Command("Yangi suhbat", Command.SCREEN, 2);
    private final Command cmdImgRefresh = new Command("Yangilash", Command.OK, 1);
    private final Command cmdImgList = new Command("Ekran ro'yxati", Command.SCREEN, 2);
    private final Command cmdNotifRefresh = new Command("Yangilash", Command.SCREEN, 2);

    private SplashCanvas splash;
    private List menuList;
    private List groupList;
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
    private List variantList;
    private Form aiForm;
    private TextBox aiBox;
    private List notifList;
    private List notifMenu;
    private TextBox replyBox;
    private ImageCanvas imageCanvas;

    private final Image[] icons = new Image[10];

    private int mode = MODE_NET;
    private String baseUrl;
    private String pin = "";
    private String btAddr = "";
    private String btName = "";
    private String smsNumber = "";
    private int smsCounter;

    private Vector commands = new Vector();
    /** Bosh menyu elementlari: String[2] {"S"|"G", buyruq id yoki guruh nomi}. */
    private Vector menuEntries = new Vector();
    private Vector groupCmds = new Vector();
    private String currentGroup = "";
    private Vector btDevices = new Vector();
    private String[] pendingCmd;
    private String[] lastCmd;
    private String lastArg = "";
    private Hashtable lastArgs = new Hashtable();
    private Displayable resultBack;
    private int notifIndex;
    private boolean screenShown;
    private Image lastImage;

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
        splash.setStatus(isConfigured() ? MODE_NAMES[mode] : "Sozlash kerak");
        display.setCurrent(splash);
        new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(1200);
                } catch (InterruptedException ignored) {
                    // davom etamiz
                }
                afterSplash();
            }
        }).start();
    }

    private void afterSplash() {
        if (!isConfigured()) {
            showSettings();
        } else {
            display.setCurrent(menuList);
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

    private Image loadImage(String name) {
        try {
            return Image.createImage(name);
        } catch (IOException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Guruh / maxsus buyruq uchun ikonka raqami (res/i0.png ... i9.png). */
    static int iconIndex(String key) {
        String k = key.toLowerCase();
        if (k.equals(ID_SCREEN) || k.equals(ID_IMAGE) || k.indexOf("ekran") >= 0) {
            return 2;
        }
        if (k.equals(ID_AI) || k.startsWith("ai")) {
            return 5;
        }
        if (k.equals(ID_NOTIF) || k.indexOf("xabar") >= 0) {
            return 3;
        }
        if (k.indexOf("telefon") >= 0) {
            return 0;
        }
        if (k.indexOf("ovoz") >= 0 || k.indexOf("musiqa") >= 0) {
            return 1;
        }
        if (k.indexOf("taksi") >= 0) {
            return 4;
        }
        if (k.indexOf("termux") >= 0) {
            return 6;
        }
        if (k.indexOf("kompyuter") >= 0) {
            return 7;
        }
        if (k.indexOf("quvvat") >= 0) {
            return 8;
        }
        return 9;
    }

    private Image icon(String key) {
        int i = iconIndex(key);
        if (icons[i] == null) {
            icons[i] = loadImage(new StringBuffer("/i").append(i).append(".png").toString());
        }
        return icons[i];
    }

    private void buildUi() {
        splash = new SplashCanvas(loadImage("/logo.png"));

        menuList = new List("NokiaPult", List.IMPLICIT);
        menuList.setSelectCommand(cmdOpen);
        menuList.addCommand(cmdRefresh);
        menuList.addCommand(cmdSettings);
        menuList.addCommand(cmdManual);
        menuList.addCommand(cmdExit);
        menuList.setCommandListener(this);

        groupList = new List("", List.IMPLICIT);
        groupList.setSelectCommand(cmdRun);
        groupList.addCommand(cmdBack);
        groupList.setCommandListener(this);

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

        argBox = new TextBox("Argument", "", 300, TextField.ANY);
        argBox.addCommand(cmdSend);
        argBox.addCommand(cmdBack);
        argBox.setCommandListener(this);

        manualBox = new TextBox("Buyruq [argument]", "", 300, TextField.ANY);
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

        btList = new List("Bluetooth qurilmalar", List.IMPLICIT);
        btList.setSelectCommand(cmdChoose);
        btList.addCommand(cmdSearch);
        btList.addCommand(cmdBack);
        btList.setCommandListener(this);

        screenList = new List("Redmi ekrani", List.IMPLICIT);
        screenList.setSelectCommand(cmdTap);
        screenList.addCommand(cmdScrRefresh);
        screenList.addCommand(cmdScrBack);
        screenList.addCommand(cmdScrHome);
        screenList.addCommand(cmdScrUp);
        screenList.addCommand(cmdScrDown);
        screenList.addCommand(cmdScrType);
        screenList.addCommand(cmdScrImage);
        screenList.addCommand(cmdPult);
        screenList.setCommandListener(this);

        typeBox = new TextBox("Matn yozish", "", 300, TextField.ANY);
        typeBox.addCommand(cmdSend);
        typeBox.addCommand(cmdBack);
        typeBox.setCommandListener(this);

        variantList = new List("", List.IMPLICIT);
        variantList.setSelectCommand(cmdChoose);
        variantList.addCommand(cmdBack);
        variantList.setCommandListener(this);

        aiForm = new Form("AI suhbat");
        aiForm.append(new StringItem(null, "Savol bering: Variantlar > Savol. Javob o'zbekcha keladi."));
        aiForm.addCommand(cmdAsk);
        aiForm.addCommand(cmdAiNew);
        aiForm.addCommand(cmdPult);
        aiForm.setCommandListener(this);

        aiBox = new TextBox("AI ga savol", "", 300, TextField.ANY);
        aiBox.addCommand(cmdSend);
        aiBox.addCommand(cmdBack);
        aiBox.setCommandListener(this);

        notifList = new List("Xabarlar", List.IMPLICIT);
        notifList.setSelectCommand(cmdChoose);
        notifList.addCommand(cmdNotifRefresh);
        notifList.addCommand(cmdPult);
        notifList.setCommandListener(this);

        notifMenu = new List("Xabar", List.IMPLICIT);
        notifMenu.append("Javob yozish", null);
        notifMenu.append("Redmi da ochish", null);
        notifMenu.setSelectCommand(cmdChoose);
        notifMenu.addCommand(cmdBack);
        notifMenu.setCommandListener(this);

        replyBox = new TextBox("Javob", "", 300, TextField.ANY);
        replyBox.addCommand(cmdSend);
        replyBox.addCommand(cmdBack);
        replyBox.setCommandListener(this);

        imageCanvas = new ImageCanvas();
        imageCanvas.addCommand(cmdImgRefresh);
        imageCanvas.addCommand(cmdImgList);
        imageCanvas.addCommand(cmdPult);
        imageCanvas.setCommandListener(this);
    }

    private void showSettings() {
        cgMode.setSelectedIndex(mode, true);
        String shown = baseUrl;
        if (shown == null) {
            // JAR ichidagi standart manzil (faqat domen, PIN emas): qayta o'rnatilganda qayta yozmaslik uchun
            shown = getAppProperty("Pult-Url");
        }
        tfUrl.setString(shown == null ? "" : shown);
        tfPin.setString(pin);
        siBt.setText(btAddr.length() == 0 ? "tanlanmagan" : btName);
        tfSms.setString(smsNumber);
        if (isConfigured()) {
            settingsForm.addCommand(cmdBack);
        }
        display.setCurrent(settingsForm);
    }

    private String[] findCmd(String id) {
        for (int i = 0; i < commands.size(); i++) {
            String[] c = (String[]) commands.elementAt(i);
            if (c[0].equals(id)) {
                return c;
            }
        }
        return null;
    }

    private String specialTitle(String id) {
        if (ID_SCREEN.equals(id)) {
            return "Redmi ekrani";
        }
        if (ID_IMAGE.equals(id)) {
            return "Ekran rasmi";
        }
        if (ID_AI.equals(id)) {
            return "AI suhbat";
        }
        return "Xabarlar";
    }

    /** Bosh menyu: avval tezkor oynalar (bor bo'lsa), keyin guruhlar. */
    private void fillMenu() {
        menuList.deleteAll();
        menuEntries = new Vector();
        String[] specials = {ID_NOTIF, ID_AI, ID_SCREEN, ID_IMAGE};
        for (int i = 0; i < specials.length; i++) {
            if (findCmd(specials[i]) != null) {
                menuEntries.addElement(new String[] {"S", specials[i]});
                menuList.append(new StringBuffer("\u25b6 ").append(specialTitle(specials[i])).toString(),
                        icon(specials[i]));
            }
        }
        Vector gs = PultCore.groups(commands);
        for (int i = 0; i < gs.size(); i++) {
            String g = (String) gs.elementAt(i);
            menuEntries.addElement(new String[] {"G", g});
            menuList.append(g, icon(g));
        }
        StringBuffer t = new StringBuffer("NokiaPult [").append(MODE_TAGS[mode]).append(']');
        if (commands.size() == 0) {
            t.append(" bo'sh");
        }
        menuList.setTitle(t.toString());
    }

    private void showGroup(String group) {
        currentGroup = group;
        groupCmds = new Vector();
        groupList.deleteAll();
        Image ic = icon(group);
        for (int i = 0; i < commands.size(); i++) {
            String[] c = (String[]) commands.elementAt(i);
            if (c[3].equals(group)) {
                groupCmds.addElement(c);
                groupList.append("1".equals(c[2]) ? new StringBuffer(c[1]).append(" ...").toString() : c[1], ic);
            }
        }
        groupList.setTitle(group);
        display.setCurrent(groupList);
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

    private boolean textOk(String t) {
        return mode == MODE_SMS ? PultCore.isArgValid(t) : PultCore.isTextValid(t);
    }

    private String textRule() {
        return mode == MODE_SMS ? "SMS da faqat lotin harf, raqam, bo'sh joy va . , : + ' - _ (100 tagacha)"
                : "Matn 300 belgidan oshmasin";
    }

    public void commandAction(Command c, Displayable d) {
        if (c == cmdExit) {
            destroyApp(true);
            notifyDestroyed();
        } else if (d == menuList) {
            onMenuCommand(c);
        } else if (d == groupList) {
            if (c == cmdRun || c == List.SELECT_COMMAND) {
                int i = groupList.getSelectedIndex();
                if (i >= 0 && i < groupCmds.size()) {
                    resultBack = groupList;
                    onCommandChosen((String[]) groupCmds.elementAt(i));
                }
            } else {
                display.setCurrent(menuList);
            }
        } else if (d == settingsForm) {
            onSettingsCommand(c);
        } else if (d == argBox) {
            if (c == cmdSend) {
                String a = argBox.getString().trim();
                if (!textOk(a)) {
                    showError(textRule(), argBox);
                    return;
                }
                runCommand(pendingCmd, a);
            } else {
                display.setCurrent(backFor(pendingCmd));
            }
        } else if (d == variantList) {
            onVariantCommand(c);
        } else if (d == manualBox) {
            if (c == cmdSend) {
                onManualSend();
            } else {
                display.setCurrent(menuList);
            }
        } else if (d == waitForm) {
            requestSeq++; // javob kelsa ham e'tiborsiz qoldiriladi
            display.setCurrent(resultBack != null ? resultBack : menuList);
        } else if (d == resultForm) {
            if (c == cmdAgain && lastCmd != null) {
                startTask(TASK_RUN, lastCmd, lastArg);
            } else {
                display.setCurrent(resultBack != null ? resultBack : menuList);
            }
        } else if (d == screenList) {
            onScreenCommand(c);
        } else if (d == typeBox) {
            if (c == cmdSend) {
                String t = typeBox.getString().trim();
                if (t.length() == 0 || !textOk(t)) {
                    showError(textRule(), typeBox);
                    return;
                }
                screenTask("yozish", t);
            } else {
                display.setCurrent(screenList);
            }
        } else if (d == aiForm) {
            if (c == cmdAsk) {
                aiBox.setString("");
                display.setCurrent(aiBox);
            } else if (c == cmdAiNew) {
                startTask(TASK_AI, new String[] {ID_AI_RESET, "AI", "0"}, "");
            } else {
                display.setCurrent(menuList);
            }
        } else if (d == aiBox) {
            if (c == cmdSend) {
                String q = aiBox.getString().trim();
                if (q.length() == 0 || !textOk(q)) {
                    showError(textRule(), aiBox);
                    return;
                }
                addChat("Siz", q);
                startTask(TASK_AI, new String[] {ID_AI, "AI", "1"}, q);
            } else {
                display.setCurrent(aiForm);
            }
        } else if (d == notifList) {
            if (c == cmdChoose || c == List.SELECT_COMMAND) {
                int i = notifList.getSelectedIndex();
                if (i >= 0) {
                    notifIndex = i + 1;
                    notifMenu.setTitle(new StringBuffer("Xabar ").append(notifIndex).toString());
                    display.setCurrent(notifMenu);
                }
            } else if (c == cmdNotifRefresh) {
                startTask(TASK_NOTIF, new String[] {ID_NOTIF, "Xabarlar", "0"}, "");
            } else {
                display.setCurrent(menuList);
            }
        } else if (d == notifMenu) {
            if (c == cmdChoose || c == List.SELECT_COMMAND) {
                if (notifMenu.getSelectedIndex() == 0) {
                    replyBox.setString("");
                    display.setCurrent(replyBox);
                } else {
                    screenShown = false;
                    startTask(TASK_SCREEN, new String[] {ID_NOTIF_OPEN, ID_NOTIF_OPEN, "1"}, String.valueOf(notifIndex));
                }
            } else {
                display.setCurrent(notifList);
            }
        } else if (d == replyBox) {
            if (c == cmdSend) {
                String t = replyBox.getString().trim();
                if (t.length() == 0 || !textOk(t)) {
                    showError(textRule(), replyBox);
                    return;
                }
                String arg = new StringBuffer(String.valueOf(notifIndex)).append(' ').append(t).toString();
                resultBack = notifList;
                startTask(TASK_RUN, new String[] {ID_NOTIF_REPLY, "Javob", "1"}, arg);
            } else {
                display.setCurrent(notifMenu);
            }
        } else if (d == imageCanvas) {
            if (c == cmdImgRefresh) {
                startTask(TASK_IMAGE, new String[] {ID_IMAGE, "Ekran rasmi", "0"}, "");
            } else if (c == cmdImgList) {
                screenShown = false;
                screenTask(ID_SCREEN, "");
            } else {
                display.setCurrent(menuList);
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

    private Displayable backFor(String[] cmd) {
        return resultBack != null ? resultBack : menuList;
    }

    private void onMenuCommand(Command c) {
        if (c == cmdOpen || c == List.SELECT_COMMAND) {
            int i = menuList.getSelectedIndex();
            if (i < 0 || i >= menuEntries.size()) {
                return;
            }
            String[] e = (String[]) menuEntries.elementAt(i);
            if ("G".equals(e[0])) {
                showGroup(e[1]);
            } else {
                resultBack = menuList;
                String[] cmd = findCmd(e[1]);
                if (cmd != null) {
                    onCommandChosen(cmd);
                }
            }
        } else if (c == cmdRefresh) {
            if (mode == MODE_SMS) {
                showError("SMS rejimida ro'yxat olinmaydi. Ro'yxatni bir marta Internet yoki Bluetooth orqali yangilang "
                        + "yoki 'Qo'lda buyruq' dan foydalaning.", menuList);
            } else {
                startTask(TASK_LIST, null, "");
            }
        } else if (c == cmdSettings) {
            showSettings();
        } else if (c == cmdManual) {
            display.setCurrent(manualBox);
        }
    }

    /** Buyruq tanlandi: maxsus oyna, variantlar, matn yoki darhol bajarish. */
    private void onCommandChosen(String[] cmd) {
        String id = cmd[0];
        boolean special = ID_SCREEN.equals(id) || ID_IMAGE.equals(id) || ID_AI.equals(id) || ID_NOTIF.equals(id);
        if (special && mode == MODE_SMS) {
            showError("Bu oyna faqat Internet yoki Bluetooth orqali ishlaydi", backFor(cmd));
            return;
        }
        if (ID_SCREEN.equals(id)) {
            screenShown = false;
            screenTask(ID_SCREEN, "");
        } else if (ID_IMAGE.equals(id)) {
            startTask(TASK_IMAGE, cmd, "");
        } else if (ID_AI.equals(id)) {
            display.setCurrent(aiForm);
        } else if (ID_NOTIF.equals(id)) {
            startTask(TASK_NOTIF, cmd, "");
        } else if ("1".equals(cmd[2])) {
            pendingCmd = cmd;
            Vector vs = PultCore.variants(cmd[4]);
            if (vs.size() > 0) {
                variantList.deleteAll();
                for (int i = 0; i < vs.size(); i++) {
                    variantList.append((String) vs.elementAt(i), null);
                }
                variantList.append(OTHER, null);
                variantList.setTitle(cmd[1]);
                display.setCurrent(variantList);
            } else {
                openArgBox(cmd);
            }
        } else {
            runCommand(cmd, "");
        }
    }

    private void openArgBox(String[] cmd) {
        pendingCmd = cmd;
        argBox.setTitle(cmd[1]);
        String last = (String) lastArgs.get(cmd[0]);
        argBox.setString(last == null ? "" : last);
        display.setCurrent(argBox);
    }

    private void onVariantCommand(Command c) {
        if (c == cmdChoose || c == List.SELECT_COMMAND) {
            int i = variantList.getSelectedIndex();
            if (i < 0) {
                return;
            }
            String v = variantList.getString(i);
            if (OTHER.equals(v)) {
                openArgBox(pendingCmd);
            } else if (!textOk(v)) {
                showError(textRule(), variantList);
            } else {
                runCommand(pendingCmd, v);
            }
        } else {
            display.setCurrent(backFor(pendingCmd));
        }
    }

    private void runCommand(String[] cmd, String arg) {
        if (arg.length() > 0) {
            lastArgs.put(cmd[0], arg);
            saveArgs();
        }
        startTask(TASK_RUN, cmd, arg);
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
            fillMenu();
            if (c == cmdPing) {
                startTask(TASK_PING, null, "");
            } else {
                display.setCurrent(menuList);
                if (mode != MODE_SMS) {
                    startTask(TASK_LIST, null, "");
                }
            }
        } else if (c == cmdBack) {
            display.setCurrent(menuList);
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
        if (!textOk(arg)) {
            showError(textRule(), manualBox);
            return;
        }
        resultBack = menuList;
        startTask(TASK_RUN, new String[] {id, id, arg.length() > 0 ? "1" : "0", PultCore.DEFAULT_GROUP, ""}, arg);
    }

    // ---------------- Ekran va AI oynalari ----------------

    private void onScreenCommand(Command c) {
        if (c == cmdTap || c == List.SELECT_COMMAND) {
            int i = screenList.getSelectedIndex();
            if (i >= 0) {
                screenTask("bos", String.valueOf(i + 1));
            }
        } else if (c == cmdScrRefresh) {
            screenTask(ID_SCREEN, "");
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
        } else if (c == cmdScrImage) {
            startTask(TASK_IMAGE, new String[] {ID_IMAGE, "Ekran rasmi", "0"}, "");
        } else if (c == cmdPult) {
            display.setCurrent(menuList);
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
            showInfo(joinLines(info, "Ekranda matn yo'q"), screenList);
        } else {
            display.setCurrent(screenList);
        }
    }

    private static String joinLines(Vector v, String empty) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < v.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append((String) v.elementAt(i));
        }
        return sb.length() == 0 ? empty : sb.toString();
    }

    /** AI suhbatiga qator qo'shadi (oxirgi 12 ta qoladi - xotira tejash uchun). */
    private void addChat(String who, String text) {
        while (aiForm.size() >= 13) {
            aiForm.delete(1);
        }
        StringItem it = new StringItem(new StringBuffer(who).append(':').toString(), text);
        aiForm.append(it);
        try {
            display.setCurrentItem(it);
        } catch (RuntimeException ignored) {
            // ba'zi telefonlarda qo'llanmaydi
        }
    }

    private void showNotifs(String body) {
        String payload = PultCore.okPayload(body);
        Vector items = PultCore.screenItems(payload);
        Vector info = PultCore.screenInfo(payload);
        notifList.deleteAll();
        Image ic = icon(ID_NOTIF);
        for (int i = 0; i < items.size(); i++) {
            notifList.append((String) items.elementAt(i), ic);
        }
        notifList.setTitle(info.size() > 0 ? (String) info.elementAt(0) : "Xabarlar");
        if (items.size() == 0) {
            showInfo(joinLines(info, "Yangi xabar yo'q"), notifList);
        } else {
            display.setCurrent(notifList);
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
        } else if (kind == TASK_IMAGE) {
            waitText.setText("Redmi ekrani rasmga olinmoqda...");
        } else if (kind == TASK_AI) {
            waitText.setText("AI o'ylayapti...");
        } else if (kind == TASK_NOTIF) {
            waitText.setText("Xabarlar olinmoqda...");
        } else if (kind == TASK_RUN) {
            lastArg = arg;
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
        Displayable back;
        if (kind == TASK_PING || kind == TASK_DEVICES) {
            back = settingsForm;
        } else if (kind == TASK_INQUIRY) {
            back = btList;
        } else if (kind == TASK_SCREEN && screenShown) {
            back = screenList;
        } else if (kind == TASK_AI) {
            back = aiForm;
        } else if (kind == TASK_IMAGE && lastImage != null) {
            back = imageCanvas;
        } else if (resultBack != null && kind != TASK_LIST) {
            back = resultBack;
        } else {
            back = menuList;
        }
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
        if (!PultCore.isOk(body) && kind != TASK_PING && kind != TASK_LIST && kind != TASK_RUN) {
            showError(PultCore.errorText(body), back);
            return;
        }
        if (kind == TASK_SCREEN) {
            showScreen(body);
        } else if (kind == TASK_IMAGE) {
            showImage(body, back);
        } else if (kind == TASK_AI) {
            String t = PultCore.okPayload(body);
            if (t.startsWith("kod=0\n")) {
                t = t.substring(6);
            }
            addChat("AI", t);
            display.setCurrent(aiForm);
        } else if (kind == TASK_NOTIF) {
            showNotifs(body);
        } else if (kind == TASK_PING) {
            if (PultCore.isOk(body)) {
                String t = mode == MODE_SMS ? PultCore.okPayload(body) : body.trim();
                showInfo(new StringBuffer("Ulanish bor:\n").append(t).toString(), menuList);
                if (mode != MODE_SMS) {
                    startTaskLater();
                }
            } else {
                showError(PultCore.errorText(body), settingsForm);
            }
        } else if (kind == TASK_LIST) {
            Vector v = PultCore.parseList(body);
            if (v == null) {
                showError(PultCore.errorText(body), menuList);
                return;
            }
            commands = v;
            saveList(body);
            fillMenu();
            display.setCurrent(menuList);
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

    private void showImage(String body, Displayable back) {
        byte[] data = PultCore.imageFromPayload(PultCore.okPayload(body));
        if (data == null || data.length == 0) {
            showError("Rasm kelmadi (Redmi ekrani yoniqmi?)", back);
            return;
        }
        Image img;
        try {
            img = Image.createImage(data, 0, data.length);
        } catch (RuntimeException e) {
            showError("Rasmni ochib bo'lmadi", back);
            return;
        }
        lastImage = img;
        imageCanvas.setImage(img, "");
        display.setCurrent(imageCanvas);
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
    // 1: sozlamalar, 2: oxirgi ro'yxat, 3: SMS hisoblagichi, 4: oxirgi argumentlar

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
            if (rs.getNumRecords() >= 4) {
                byte[] b = rs.getRecord(4);
                if (b != null) {
                    lastArgs = PultCore.decodeArgs(PultCore.fromUtf8(b, b.length));
                }
            }
        } catch (RecordStoreException e) {
            baseUrl = null;
        } finally {
            closeQuietly(rs);
        }
        fillMenu();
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

    private void saveArgs() {
        putRecord(4, PultCore.utf8(PultCore.encodeArgs(lastArgs)));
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
