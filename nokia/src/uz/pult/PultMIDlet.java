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
public final class PultMIDlet extends MIDlet
        implements CommandListener, LiveCanvas.Sender, MusicCanvas.Sender, WebCanvas.Sender {

    private static final String STORE = "pult";
    static final int MODE_NET = 0;
    static final int MODE_BT = 1;
    static final int MODE_SMS = 2;
    /** Yo'lni ilova o'zi tanlaydi: Bluetooth bo'lsa Bluetooth, bo'lmasa Internet. */
    static final int MODE_AUTO = 3;

    private static final int TASK_PING = 1;
    private static final int TASK_LIST = 2;
    private static final int TASK_RUN = 3;
    private static final int TASK_DEVICES = 4;
    private static final int TASK_INQUIRY = 5;
    private static final int TASK_SCREEN = 6;
    private static final int TASK_IMAGE = 7;
    private static final int TASK_AI = 8;
    private static final int TASK_NOTIF = 9;
    private static final int TASK_SUGGEST = 10;

    /** Maxsus oynali buyruqlar (server ro'yxatida bo'lsa ishlatiladi). */
    static final String ID_SCREEN = "ekran";
    static final String ID_IMAGE = "ekran_rasm";
    static final String ID_AI = "ai";
    static final String ID_AI_RESET = "ai_yangi";
    static final String ID_NOTIF = "xabarlar";
    static final String ID_NOTIF_OPEN = "xabar_och";
    static final String ID_NOTIF_REPLY = "xabar_javob";
    static final String ID_NOTIF_TEXT = "xabar_matn";
    static final String ID_SUGGEST = "ai_javob";
    static final String ID_LIVE = "jonli";
    static final String ID_MUSIC = "musiqa_pult";
    static final String ID_SMART = "aqlli";
    static final String ID_WATCH = "kuzat";
    static final String ID_WEB = "brauzer";
    /** Menyuda ko'rsatilmaydigan (ichki) buyruqlar guruhi. */
    private static final String HIDDEN_GROUP = "~";

    /** Avto yangilash oralig'i, kuzatuv oralig'i va tayyor nonce yaroqlilik muddati (server: 120 s). */
    private static final int AUTO_MS = 1500;
    static int watchMs = 25000;
    private static final long NONCE_MS = 90000L;

    /** Bluetooth oxirgi so'rovdan keyin shuncha ochiq turadi: keyingi sahifa va buyruq qayta ulanmasdan tez ketadi. */
    static int btIdleMs = 90000;

    private static final String[] MODE_NAMES = {"Internet", "Bluetooth", "SMS", "Avto"};
    private static final String[] MODE_TAGS = {"NET", "BT", "SMS", "AVTO"};
    /** Sozlamalardagi tartib. */
    private static final int[] MODE_ORDER = {MODE_AUTO, MODE_BT, MODE_NET, MODE_SMS};
    private static final String[] MODE_LABELS = {"Avto (o'zi tanlaydi)", "Faqat Bluetooth", "Faqat Internet", "SMS"};
    private static final int SETTINGS_VERSION = 2;

    /** Brauzer: sahifa qanday ochilyapti. */
    private static final int WEB_NEW = 0;
    private static final int WEB_NEXT = 1;
    private static final int WEB_PREV = 2;
    private static final int WEB_RELOAD = 3;
    private static final int WEB_KEEP = 8;
    private static final String BT_AUTO = "o'zi topadi";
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
    private final Command cmdLiveType = new Command("Matn yozish", Command.SCREEN, 2);
    private final Command cmdLiveHelp = new Command("Tugmalar", Command.SCREEN, 3);
    private final Command cmdLiveList = new Command("Ekran ro'yxati", Command.SCREEN, 4);
    private final Command cmdWebFind = new Command("Qidirish / sayt", Command.SCREEN, 1);
    private final Command cmdWebHome = new Command("Bosh sahifa", Command.SCREEN, 2);
    private final Command cmdWebReload = new Command("Yangilash", Command.SCREEN, 3);
    private final Command cmdWebHelp = new Command("Tugmalar", Command.SCREEN, 4);
    private final Command cmdWebExit = new Command("Pult", Command.SCREEN, 5);
    private final Command cmdWebGo = new Command("Ochish", Command.OK, 1);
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
    private LiveCanvas liveCanvas;
    private MusicCanvas musicCanvas;
    private Form helpForm;
    private WebCanvas webCanvas;
    private TextBox webBox;
    private Form webHelp;
    private List suggestList;

    private final Image[] icons = new Image[16];

    private int mode = MODE_AUTO;
    /** Avto rejimda oxirgi ishlagan yo'l (MODE_BT yoki MODE_NET) va u shu safar tekshirilganmi. */
    private volatile int link = MODE_BT;
    private volatile boolean linkKnown;
    private volatile boolean probing;
    private long btUsedAt;
    private Thread btCloser;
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
    private TextBox btBox;
    private String[] pendingCmd;
    private String[] lastCmd;
    private String lastArg = "";
    private Hashtable lastArgs = new Hashtable();
    private Displayable resultBack;
    private int notifIndex;
    private boolean screenShown;
    private Image lastImage;
    /** Rasm oynasi kamera (yoki boshqa buyruq) natijasini ko'rsatyaptimi. */
    private boolean photo;
    private Vector notifActs = new Vector();
    private Displayable typeBack;

    // jonli pult va musiqa: ketma-ket ishlaydigan bitta fon oqimi
    private final Object bgLock = new Object();
    private boolean bgBusy;
    /** Navbatdagi amal {buyruq id, amal, a, b}; faqat oxirgisi saqlanadi. */
    private String[] bgNext;

    // zanjir nonce
    private String readyNonce;
    private long readyAt;

    // brauzer: hozirgi sahifa {hujjat, qism, jami, sarlavha, manzil}, matni va orqaga qaytish uchun oxirgi sahifalar
    private String[] webHead;
    private String webText = "";
    private final Vector webHist = new Vector();
    private volatile int webSeq;
    private boolean bigFont;

    // kuzatuv
    private volatile boolean watchOn;
    private Thread watchThread;
    private String watchToken = "";
    private boolean watchLost;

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
                startWatch();
            }
        }
    }

    protected void pauseApp() {
    }

    protected void destroyApp(boolean unconditional) {
        watchOn = false;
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
        return mode != MODE_SMS || PultCore.isPhoneValid(smsNumber);
    }

    /** So'rov ketadigan yo'l. */
    private int way() {
        return mode == MODE_AUTO ? link : mode;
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

    /** Guruh / maxsus buyruq uchun ikonka raqami (res/i0.png ... i15.png). */
    static int iconIndex(String key) {
        String k = key.toLowerCase();
        if (k.equals(ID_LIVE)) {
            return 14;
        }
        if (k.equals(ID_WATCH)) {
            return 15;
        }
        if (k.equals(ID_SMART) || k.startsWith("rejim")) {
            return 13;
        }
        if (k.indexOf("kamera") >= 0) {
            return 10;
        }
        if (k.indexOf("internet") >= 0 || k.equals(ID_WEB)) {
            return 11;
        }
        if (k.indexOf("eslatma") >= 0) {
            return 12;
        }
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
        for (int i = 0; i < MODE_LABELS.length; i++) {
            cgMode.append(MODE_LABELS[i], null);
        }
        tfUrl = new TextField("Server manzili (Internet)", "", 120, TextField.URL);
        tfPin = new TextField("PIN", "", 32, TextField.ANY | TextField.PASSWORD);
        siBt = new StringItem("Bluetooth qurilma", BT_AUTO);
        tfSms = new TextField("Telefon raqami (SMS)", "", 16, TextField.PHONENUMBER);
        settingsForm.append(cgMode);
        settingsForm.append(tfUrl);
        settingsForm.append(tfPin);
        settingsForm.append(siBt);
        settingsForm.append(tfSms);
        settingsForm.append(new StringItem(null,
                "Avto: Redmi yaqin bo'lsa Bluetooth, bo'lmasa Internet (abc.ngrok-free.dev). "
                + "Bluetooth uchun ikkala telefonni bir marta bog'lang (juftlang) va Redmi da PultKoprik ni yoqing. SMS: Redmi raqami."));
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

        btBox = new TextBox("Redmi Bluetooth manzili", "", 20, TextField.ANY);
        btBox.addCommand(cmdSave);
        btBox.addCommand(cmdBack);
        btBox.setCommandListener(this);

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
        notifMenu.setSelectCommand(cmdChoose);
        notifMenu.addCommand(cmdBack);
        notifMenu.setCommandListener(this);

        replyBox = new TextBox("Javob", "", 300, TextField.ANY);
        replyBox.addCommand(cmdSend);
        replyBox.addCommand(cmdBack);
        replyBox.setCommandListener(this);

        liveCanvas = new LiveCanvas(this);
        liveCanvas.addCommand(cmdLiveType);
        liveCanvas.addCommand(cmdLiveHelp);
        liveCanvas.addCommand(cmdLiveList);
        liveCanvas.addCommand(cmdPult);
        liveCanvas.setCommandListener(this);

        musicCanvas = new MusicCanvas(this);
        musicCanvas.addCommand(cmdPult);
        musicCanvas.setCommandListener(this);

        helpForm = new Form("Tugmalar");
        helpForm.append(new StringItem(null, "Joystik - kursor\nO'rta tugma yoki 5 - bosish\n9 - uzoq bosish\n"
                + "2/8 - tepaga/pastga varaqlash\n4/6 - chapga/o'ngga varaqlash\n3 - kattalashtirish (3 daraja)\n"
                + "7 - orqaga\n0 - bosh ekran\n1 - ekranni yoqish\n* - avto yangilash (internet sarflaydi)\n"
                + "# - yangilash\nVariantlar > Matn yozish"));
        helpForm.addCommand(cmdBack);
        helpForm.setCommandListener(this);

        webCanvas = new WebCanvas(this);
        webCanvas.addCommand(cmdWebFind);
        webCanvas.addCommand(cmdWebHome);
        webCanvas.addCommand(cmdWebReload);
        webCanvas.addCommand(cmdWebHelp);
        webCanvas.addCommand(cmdWebExit);
        webCanvas.addCommand(cmdBack);
        webCanvas.setCommandListener(this);

        webBox = new TextBox("Sayt yoki qidiruv", "", 300, TextField.ANY);
        webBox.addCommand(cmdWebGo);
        webBox.addCommand(cmdBack);
        webBox.setCommandListener(this);

        webHelp = new Form("Tugmalar");
        webHelp.append(new StringItem(null, "Joystik tepa/past - havola tanlash, surish\nO'rta tugma yoki 5 - ochish\n"
                + "2/8 - varaqlash\n4/6 - oldingi/keyingi qism\n0 - qidirish yoki sayt nomi (kun.uz)\n* - orqaga\n"
                + "# - bosh sahifa\n1 - sahifa boshi\n3 - yozuvni kattalashtirish\n"
                + "Sahifani Redmi o'z interneti bilan olib beradi: faqat matn va havolalar, rasm va video yo'q."));
        webHelp.addCommand(cmdBack);
        webHelp.setCommandListener(this);

        suggestList = new List("AI taklifi", List.IMPLICIT);
        suggestList.setSelectCommand(cmdChoose);
        suggestList.addCommand(cmdBack);
        suggestList.setCommandListener(this);

        imageCanvas = new ImageCanvas();
        imageCanvas.addCommand(cmdImgRefresh);
        imageCanvas.addCommand(cmdImgList);
        imageCanvas.addCommand(cmdPult);
        imageCanvas.setCommandListener(this);
    }

    private void showSettings() {
        selectMode(mode);
        String shown = baseUrl;
        if (shown == null) {
            // JAR ichidagi standart manzil (faqat domen, PIN emas): qayta o'rnatilganda qayta yozmaslik uchun
            shown = getAppProperty("Pult-Url");
        }
        tfUrl.setString(shown == null ? "" : shown);
        tfPin.setString(pin);
        siBt.setText(btAddr.length() == 0 ? BT_AUTO : btName);
        tfSms.setString(smsNumber);
        if (isConfigured()) {
            settingsForm.addCommand(cmdBack);
        }
        display.setCurrent(settingsForm);
    }

    private void selectMode(int m) {
        for (int i = 0; i < MODE_ORDER.length; i++) {
            if (MODE_ORDER[i] == m) {
                cgMode.setSelectedIndex(i, true);
            }
        }
    }

    private int chosenMode() {
        int i = cgMode.getSelectedIndex();
        return i < 0 ? MODE_AUTO : MODE_ORDER[i];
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
        if (ID_WEB.equals(id)) {
            return "Internet";
        }
        if (ID_SCREEN.equals(id)) {
            return "Redmi ekrani";
        }
        if (ID_IMAGE.equals(id)) {
            return "Ekran rasmi";
        }
        if (ID_AI.equals(id)) {
            return "AI suhbat";
        }
        if (ID_LIVE.equals(id)) {
            return "Jonli pult";
        }
        if (ID_SMART.equals(id)) {
            return "Aqlli buyruq";
        }
        if (ID_MUSIC.equals(id)) {
            return "Musiqa pulti";
        }
        if (ID_WATCH.equals(id)) {
            return !watchOn ? "Kuzatuv: o'chiq" : (watchLost ? "Kuzatuv: aloqa yo'q" : "Kuzatuv: yoqilgan");
        }
        return "Xabarlar";
    }

    /** Bosh menyu: avval tezkor oynalar (bor bo'lsa), keyin guruhlar. */
    private void fillMenu() {
        menuList.deleteAll();
        menuEntries = new Vector();
        String[] specials = {ID_WEB, ID_NOTIF, ID_LIVE, ID_AI, ID_SMART, ID_MUSIC, ID_WATCH, ID_SCREEN, ID_IMAGE};
        boolean live = findCmd(ID_LIVE) != null;
        for (int i = 0; i < specials.length; i++) {
            boolean old = ID_SCREEN.equals(specials[i]) || ID_IMAGE.equals(specials[i]);
            // brauzer server eski bo'lsa ham ko'rinadi: bosilganda nima qilish kerakligi aytiladi
            boolean has = findCmd(specials[i]) != null || ID_WEB.equals(specials[i]) && commands.size() > 0;
            if (has && !(live && old)) { // jonli pult bor bo'lsa ular "Ekran" guruhida qoladi
                menuEntries.addElement(new String[] {"S", specials[i]});
                menuList.append(new StringBuffer("\u25b6 ").append(specialTitle(specials[i])).toString(),
                        icon(specials[i]));
            }
        }
        Vector gs = PultCore.groups(commands);
        for (int i = 0; i < gs.size(); i++) {
            String g = (String) gs.elementAt(i);
            if (HIDDEN_GROUP.equals(g)) {
                continue;
            }
            menuEntries.addElement(new String[] {"G", g});
            menuList.append(g, icon(g));
        }
        updateMenuTitle();
    }

    private void updateMenuTitle() {
        int m = mode == MODE_AUTO && linkKnown ? link : mode;
        StringBuffer t = new StringBuffer("NokiaPult [").append(MODE_TAGS[m]).append(']');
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
                if (typeBack == liveCanvas) {
                    typeOnLive(t);
                } else {
                    screenTask("yozish", t);
                }
            } else {
                display.setCurrent(typeBack != null ? typeBack : screenList);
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
                    showNotifMenu();
                }
            } else if (c == cmdNotifRefresh) {
                startTask(TASK_NOTIF, new String[] {ID_NOTIF, "Xabarlar", "0"}, "");
            } else {
                display.setCurrent(menuList);
            }
        } else if (d == notifMenu) {
            if (c == cmdChoose || c == List.SELECT_COMMAND) {
                onNotifAction(notifMenu.getSelectedIndex());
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
        } else if (d == suggestList) {
            if (c == cmdChoose || c == List.SELECT_COMMAND) {
                int i = suggestList.getSelectedIndex();
                if (i >= 0) {
                    replyBox.setString(suggestList.getString(i));
                    display.setCurrent(replyBox);
                }
            } else {
                display.setCurrent(notifMenu);
            }
        } else if (d == liveCanvas) {
            if (c == cmdLiveType) {
                typeBack = liveCanvas;
                typeBox.setString("");
                display.setCurrent(typeBox);
            } else if (c == cmdLiveHelp) {
                display.setCurrent(helpForm);
            } else {
                liveCanvas.setAuto(false);
                if (c == cmdLiveList) {
                    screenShown = false;
                    resultBack = liveCanvas;
                    screenTask(ID_SCREEN, "");
                } else {
                    display.setCurrent(menuList);
                }
            }
        } else if (d == helpForm) {
            display.setCurrent(liveCanvas);
        } else if (d == musicCanvas) {
            display.setCurrent(menuList);
        } else if (d == btBox) {
            if (c != cmdSave) {
                display.setCurrent(btList);
                return;
            }
            String a = PultCore.btAddress(btBox.getString());
            if (a == null) {
                showError("Manzil 12 ta belgi: 0-9 raqam va A-F harf. Masalan 5C40714AB2F0", btBox);
            } else {
                chooseBt("Redmi", a);
            }
        } else if (d == webCanvas) {
            onWebCommand(c);
        } else if (d == webHelp) {
            display.setCurrent(webCanvas);
        } else if (d == webBox) {
            String t = webBox.getString().trim();
            if (c == cmdWebGo && t.length() > 0) {
                if (!textOk(t)) {
                    showError(textRule(), webBox);
                    return;
                }
                display.setCurrent(webCanvas);
                web(t, WEB_NEW);
            } else {
                display.setCurrent(webCanvas);
            }
        } else if (d == imageCanvas) {
            if (photo) {
                if (c == cmdImgRefresh && lastCmd != null) {
                    startTask(TASK_RUN, lastCmd, lastArg);
                } else {
                    display.setCurrent(resultBack != null ? resultBack : menuList);
                }
            } else if (c == cmdImgRefresh) {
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
                    chooseBt(dev[0], dev[1]);
                } else if (i == btDevices.size()) {
                    startTask(TASK_INQUIRY, null, "");
                } else {
                    btBox.setString(btAddr);
                    display.setCurrent(btBox);
                }
            } else if (c == cmdSearch) {
                startTask(TASK_INQUIRY, null, "");
            } else {
                display.setCurrent(settingsForm);
            }
        }
    }

    /** Redmi tanlandi: PIN kiritilgan bo'lsa darhol saqlab ulanadi. */
    private void chooseBt(String name, String addr) {
        btName = name;
        btAddr = addr;
        siBt.setText(btName);
        link = MODE_BT;
        if (chosenMode() == MODE_NET || chosenMode() == MODE_SMS) {
            selectMode(MODE_AUTO);
        }
        if (tfPin.getString().trim().length() >= 4) {
            onSettingsCommand(cmdSave);
        } else {
            display.setCurrent(settingsForm);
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
                } else if (ID_WEB.equals(e[1])) {
                    showError("Bu oyna uchun Redmi dagi (Termux) serverni yangilang, keyin shu yerda Variantlar > Yangilash.", menuList);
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
        boolean special = ID_WEB.equals(id) || ID_LIVE.equals(id) || ID_MUSIC.equals(id) || ID_WATCH.equals(id) || ID_SCREEN.equals(id) || ID_IMAGE.equals(id) || ID_AI.equals(id) || ID_NOTIF.equals(id);
        if (special && mode == MODE_SMS) {
            showError("Bu oyna faqat Internet yoki Bluetooth orqali ishlaydi", backFor(cmd));
            return;
        }
        if (ID_WEB.equals(id)) {
            display.setCurrent(webCanvas);
            if (webHead == null) {
                web("", WEB_NEW);
            }
        } else if (ID_LIVE.equals(id)) {
            display.setCurrent(liveCanvas);
            live("wake", 0, 0);
        } else if (ID_MUSIC.equals(id)) {
            display.setCurrent(musicCanvas);
            music("info");
        } else if (ID_WATCH.equals(id)) {
            toggleWatch();
        } else if (ID_SCREEN.equals(id)) {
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
            int m = chosenMode();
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
            if (m == MODE_AUTO && u == null && tfUrl.getString().trim().length() > 0) {
                showError("Server manzili noto'g'ri. Internet kerak bo'lmasa, uni o'chirib qo'ying.", settingsForm);
                return;
            }
            if (m == MODE_SMS && !PultCore.isPhoneValid(s)) {
                showError("Telefon raqamini to'g'ri kiriting, masalan +998901234567", settingsForm);
                return;
            }
            if (m != mode || !p.equals(pin)) {
                linkKnown = false;
                takeNonce();
            }
            if (u == null) {
                link = MODE_BT;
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
            startWatch();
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
            typeBack = screenList;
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

    // ---------------- xabar menyusi ----------------

    private void addNotifAct(String id, String title) {
        if (findCmd(id) != null) {
            notifActs.addElement(id);
            notifMenu.append(title, icon(id));
        }
    }

    private void showNotifMenu() {
        notifMenu.deleteAll();
        notifActs = new Vector();
        addNotifAct(ID_NOTIF_TEXT, "To'liq o'qish");
        addNotifAct(ID_NOTIF_REPLY, "Javob yozish");
        addNotifAct(ID_SUGGEST, "AI javob taklifi");
        addNotifAct(ID_NOTIF_OPEN, "Redmi da ochish");
        notifMenu.setTitle(new StringBuffer("Xabar ").append(notifIndex).toString());
        display.setCurrent(notifMenu);
    }

    private void onNotifAction(int i) {
        if (i < 0 || i >= notifActs.size()) {
            return;
        }
        String id = (String) notifActs.elementAt(i);
        String n = String.valueOf(notifIndex);
        if (ID_NOTIF_REPLY.equals(id)) {
            replyBox.setString("");
            display.setCurrent(replyBox);
        } else if (ID_NOTIF_TEXT.equals(id)) {
            resultBack = notifMenu;
            startTask(TASK_RUN, new String[] {id, "Xabar", "1"}, n);
        } else if (ID_SUGGEST.equals(id)) {
            resultBack = notifMenu;
            startTask(TASK_SUGGEST, new String[] {id, "AI taklifi", "1"}, n);
        } else {
            screenShown = false;
            resultBack = notifList;
            startTask(TASK_SCREEN, new String[] {id, id, "1"}, n);
        }
    }

    private void showSuggestions(String body) {
        Vector v = PultCore.screenItems(PultCore.okPayload(body));
        suggestList.deleteAll();
        for (int i = 0; i < v.size(); i++) {
            suggestList.append((String) v.elementAt(i), icon(ID_AI));
        }
        if (v.size() == 0) {
            showError("AI taklif bermadi", notifMenu);
        } else {
            display.setCurrent(suggestList);
        }
    }

    // ---------------- Internet oynasi (matnli brauzer) ----------------

    private void onWebCommand(Command c) {
        if (c == cmdWebFind) {
            webAddress();
        } else if (c == cmdWebHome) {
            webHome();
        } else if (c == cmdWebReload) {
            webReload();
        } else if (c == cmdWebHelp) {
            display.setCurrent(webHelp);
        } else if (c == cmdWebExit) {
            display.setCurrent(menuList);
        } else {
            webBack();
        }
    }

    public void webAddress() {
        webBox.setString("");
        display.setCurrent(webBox);
    }

    public void webHome() {
        web("", WEB_NEW);
    }

    private void webReload() {
        if (webHead != null && webHead[4].length() == 0 && Integer.parseInt(webHead[2]) > 1) {
            // manzili juda uzun sahifa: serverdagi nusxasi
            web(new StringBuffer("@").append(webHead[0]).append(" p").append(webHead[1]).toString(), WEB_RELOAD);
        } else {
            web(webHead == null ? "" : webHead[4], WEB_RELOAD);
        }
    }

    public void webFont(boolean big) {
        bigFont = big;
        saveSettings();
    }

    public void webLink(int number) {
        if (webHead != null && number > 0) {
            web(new StringBuffer("@").append(webHead[0]).append(' ').append(number).toString(), WEB_NEW);
        }
    }

    public void webPart(int dir) {
        if (webHead != null) {
            int p = Integer.parseInt(webHead[1]) + dir;
            web(new StringBuffer("@").append(webHead[0]).append(" p").append(p).toString(), dir > 0 ? WEB_NEXT : WEB_PREV);
        }
    }

    /** Orqaga: yuklanayotgan bo'lsa bekor qiladi, keyin oldingi sahifa (xotiradan, darhol), oxirida menyu. */
    public void webBack() {
        if (webCanvas.isBusy()) {
            webSeq++;
            webCanvas.setBusy(false);
            if (webHead != null) {
                return;
            }
        }
        Object[] h = null;
        synchronized (webHist) {
            if (webHist.size() > 0) {
                h = (Object[]) webHist.lastElement();
                webHist.removeElementAt(webHist.size() - 1);
            }
        }
        if (h == null) {
            display.setCurrent(menuList);
        } else {
            showWeb((String[]) h[0], (String) h[1], (int[]) h[2], false);
        }
    }

    private void showWeb(String[] head, String text, int[] at, boolean bottom) {
        webHead = head;
        webText = text;
        webCanvas.setTitle(head[3]);
        webCanvas.setPage(text, Integer.parseInt(head[1]), Integer.parseInt(head[2]), at, bottom);
    }

    private void web(final String arg, final int how) {
        webSeq++;
        final int seq = webSeq;
        webCanvas.setBusy(true);
        new Thread(new Runnable() {
            public void run() {
                String r;
                try {
                    r = fastRun(ID_WEB, arg);
                } catch (SecurityException e) {
                    r = "ERR Ruxsat berilmadi. Ilova ruxsatlarida Tarmoq va Ulanish ga ruxsat bering.";
                } catch (IOException e) {
                    r = new StringBuffer("ERR Ulanib bo'lmadi: ").append(e.getMessage()).append(hint()).toString();
                } catch (RuntimeException e) {
                    r = new StringBuffer("ERR ").append(e.toString()).toString();
                } finally {
                    closeBtLater();
                }
                if (seq == webSeq) {
                    webDone(how, r);
                }
            }
        }).start();
    }

    private void webDone(int how, String r) {
        String payload = PultCore.isOk(r) ? PultCore.stripCode(PultCore.okPayload(r)) : "";
        String[] head = PultCore.webHead(payload);
        webCanvas.setBusy(false);
        if (head == null) {
            String err = r != null && r.trim().startsWith("<") ? "Server o'rniga HTML sahifa keldi" : PultCore.errorText(r);
            if (webHead != null && err.startsWith("sahifa eskirgan")) {
                web(webHead[4], WEB_RELOAD); // server qayta yongan: sahifa manzili bo'yicha yana ochiladi
            } else if (webHead == null) {
                webCanvas.setPage(new StringBuffer("\u0004Sahifa ochilmadi\n").append(err).append("\n# - qayta urinish").toString(),
                        1, 1, null, false);
            } else if (display.getCurrent() == webCanvas) {
                showError(err, webCanvas);
            }
            return;
        }
        if (webHead != null && how != WEB_RELOAD) {
            keepWeb(how, head);
        }
        showWeb(head, PultCore.webBody(payload), null, how == WEB_PREV);
    }

    /** Hozirgi sahifani "orqaga" uchun saqlaydi. Oldingi qismga qaytilsa, yangi yozuv qo'shilmaydi. */
    private void keepWeb(int how, String[] next) {
        synchronized (webHist) {
            if (how == WEB_PREV) {
                if (webHist.size() > 0) {
                    String[] h = (String[]) ((Object[]) webHist.lastElement())[0];
                    if (h[0].equals(next[0]) && h[1].equals(next[1])) {
                        webHist.removeElementAt(webHist.size() - 1);
                    }
                }
                return;
            }
            webHist.addElement(new Object[] {webHead, webText, webCanvas.position()});
            while (webHist.size() > WEB_KEEP) {
                webHist.removeElementAt(0);
            }
        }
    }

    // ---------------- jonli pult va musiqa (oynani to'smasdan) ----------------

    public void live(String op, int a, int b) {
        enqueue(new String[] {ID_LIVE, op, String.valueOf(a), String.valueOf(b)});
    }

    public void music(String op) {
        enqueue(new String[] {ID_MUSIC, op, "0", "0"});
    }

    /** Jonli pultda matn yozish: yozadi, keyin rasmni yangilaydi. */
    private void typeOnLive(String text) {
        display.setCurrent(liveCanvas);
        enqueue(new String[] {"yozish", text, "0", "0"});
    }

    private void enqueue(String[] job) {
        synchronized (bgLock) {
            // rasm yangilash navbatdagi haqiqiy amalni siqib chiqarmasin
            if (bgBusy && bgNext != null && "look".equals(job[1]) && !"look".equals(bgNext[1])) {
                return;
            }
            bgNext = job;
            if (bgBusy) {
                return;
            }
            bgBusy = true;
        }
        new Thread(new Runnable() {
            public void run() {
                bgLoop();
            }
        }).start();
    }

    private void bgLoop() {
        while (true) {
            String[] job;
            synchronized (bgLock) {
                job = bgNext;
                bgNext = null;
            }
            if (job == null) {
                job = waitAuto();
            }
            if (job == null) {
                synchronized (bgLock) {
                    if (bgNext == null) {
                        bgBusy = false;
                        break;
                    }
                }
                continue;
            }
            if (ID_MUSIC.equals(job[0])) {
                musicOnce(job[1]);
            } else {
                liveOnce(job);
            }
        }
        closeBtLater();
    }

    /** Avto rejim yoqilgan va jonli pult ochiq bo'lsa - kutib, navbatdagi "look". Aks holda null. */
    private String[] waitAuto() {
        int waited = 0;
        while (liveCanvas.isAuto() && liveVisible()) {
            synchronized (bgLock) {
                if (bgNext != null) {
                    return null;
                }
            }
            if (waited >= AUTO_MS) {
                return new String[] {ID_LIVE, "look", "0", "0"};
            }
            if (!pause(100)) {
                return null;
            }
            waited += 100;
        }
        return null;
    }

    /** Kuzatuv oynasi (Alert) vaqtincha ustida turgan bo'lsa ham jonli pult ochiq hisoblanadi. */
    private boolean liveVisible() {
        Displayable cur = display.getCurrent();
        return cur == null || cur == liveCanvas || cur instanceof Alert;
    }

    private static boolean pause(int ms) {
        try {
            Thread.sleep(ms);
            return true;
        } catch (InterruptedException e) {
            return false;
        }
    }

    /** Fon so'rovi: javob matni yoki "ERR sabab" (xato tashlanmaydi). */
    private String quiet(String id, String arg) {
        try {
            String r = fastRun(id, arg);
            return r == null || r.trim().startsWith("<") ? "ERR server o'rniga HTML keldi" : r;
        } catch (SecurityException e) {
            return "ERR ulanishga ruxsat berilmadi";
        } catch (IOException e) {
            return "ERR aloqa yo'q";
        } catch (RuntimeException e) {
            return new StringBuffer("ERR ").append(e.toString()).toString();
        }
    }

    private void liveOnce(String[] job) {
        liveCanvas.setBusy(true);
        String err = null;
        String op = job[1];
        int a = 0;
        int b = 0;
        if (ID_LIVE.equals(job[0])) {
            a = Integer.parseInt(job[2]);
            b = Integer.parseInt(job[3]);
        } else {
            String r = quiet(job[0], op);
            if (!PultCore.isOk(r)) {
                err = PultCore.errorText(r);
            }
            op = "look";
        }
        if (err == null) {
            String r = quiet(ID_LIVE, liveCanvas.request(op, a, b));
            if (PultCore.isOk(r)) {
                String p = PultCore.okPayload(r);
                Image img = decodeImage(PultCore.imageFromPayload(p));
                if (img != null) {
                    liveCanvas.setImage(img, PultCore.screenDims(p));
                } else {
                    err = "rasm kelmadi";
                }
            } else {
                err = PultCore.errorText(r);
            }
        }
        liveCanvas.setBusy(false);
        if (err != null) {
            liveCanvas.setAuto(false);
            liveCanvas.setMessage(err);
        }
    }

    private void musicOnce(String op) {
        musicCanvas.setBusy(true);
        String r = quiet(ID_MUSIC, op);
        String[] info = PultCore.isOk(r) ? PultCore.musicInfo(PultCore.okPayload(r)) : null;
        musicCanvas.setBusy(false);
        if (info != null) {
            musicCanvas.setInfo(info);
        } else {
            musicCanvas.setMessage(PultCore.errorText(r));
        }
    }

    // ---------------- kuzatuv (yangi xabarda tebranish) ----------------

    private void toggleWatch() {
        watchOn = !watchOn;
        watchLost = false;
        saveWatch();
        updateWatchTitle();
        if (watchOn) {
            startWatch();
            showInfo("Kuzatuv yoqildi. Ilova ochiq tursa, Redmi ga xabar kelganda Nokia tebranib ko'rsatadi.", menuList);
        } else {
            showInfo("Kuzatuv o'chirildi.", menuList);
        }
    }

    private void updateWatchTitle() {
        for (int i = 0; i < menuEntries.size(); i++) {
            if (ID_WATCH.equals(((String[]) menuEntries.elementAt(i))[1])) {
                menuList.set(i, new StringBuffer("\u25b6 ").append(specialTitle(ID_WATCH)).toString(), icon(ID_WATCH));
            }
        }
    }

    private void startWatch() {
        if (!watchOn || mode == MODE_SMS || watchThread != null && watchThread.isAlive()) {
            return;
        }
        watchToken = "";
        watchThread = new Thread(new Runnable() {
            public void run() {
                watchLoop();
            }
        });
        watchThread.start();
    }

    private void watchLoop() {
        while (watchOn && mode != MODE_SMS) {
            String r = quiet(ID_WATCH, watchToken);
            boolean lost = !PultCore.isOk(r);
            if (!lost) {
                String p = PultCore.okPayload(r);
                String token = PultCore.watchToken(p);
                String text = PultCore.watchText(p);
                if (token != null) {
                    watchToken = token;
                }
                if (text.length() > 0 && watchOn) {
                    signal(text);
                }
            }
            closeBtLater();
            if (lost != watchLost) {
                watchLost = lost;
                updateWatchTitle();
            }
            int waited = 0;
            while (watchOn && waited < watchMs) {
                if (!pause(500)) {
                    return;
                }
                waited += 500;
            }
        }
    }

    /** Tebranish + ovoz darhol; oyna esa yozish/kutish tugagach ko'rsatiladi. */
    private void signal(String text) {
        display.vibrate(700);
        AlertType.ALARM.playSound(display);
        int waited = 0;
        while (watchOn && waited < 120000) {
            Displayable cur = display.getCurrent();
            boolean typing = cur instanceof TextBox || cur instanceof Alert || cur == waitForm || cur == settingsForm;
            if (!typing) {
                Alert a = new Alert("Redmi: yangi xabar", text, null, AlertType.ALARM);
                a.setTimeout(15000);
                display.setCurrent(a, cur != null ? cur : menuList);
                return;
            }
            if (!pause(500)) {
                return;
            }
            waited += 500;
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
        } else if (kind == TASK_AI || kind == TASK_SUGGEST) {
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
            waitText.setText("Qidirilmoqda (10-30 s)...\nRedmi ko'rinadigan bo'lsin: PultKoprik > Ko'rinadigan qilish");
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
                    closeBtLater();
                }
                if (seq != requestSeq) {
                    return; // foydalanuvchi bekor qildi
                }
                onTaskDone(kind, cmd, arg, result, err);
            }
        }).start();
    }

    private String hint() {
        if (mode == MODE_SMS) {
            return "\nBalans va raqamni tekshiring.";
        }
        if (mode == MODE_NET) {
            return "\nInternet, server va ngrok yoqilganini tekshiring.";
        }
        return "\nRedmi da Bluetooth va PultKoprik yoqilganini tekshiring.";
    }

    private Transport transport(int way) throws IOException {
        if (way == MODE_BT) {
            BtApi b = getBt();
            if (b == null) {
                throw new IOException("Bu telefonda Java Bluetooth (JSR-82) yo'q");
            }
            if (btAddr.length() == 0) {
                findRedmi(b);
            }
            b.setTarget(btAddr);
            return b;
        }
        return new HttpTransport(baseUrl);
    }

    /** Qurilma tanlanmagan: bog'langan telefonlar ichidan PultKoprik ishlayotganini topib, eslab qoladi. */
    private void findRedmi(BtApi b) throws IOException {
        synchronized (b) {
            if (btAddr.length() > 0) {
                return;
            }
            String[] d = b.locate();
            btName = d[0];
            btAddr = d[1];
        }
        saveSettings();
    }

    /** Bluetooth bitta ulanishdan foydalanadi - so'rovlar navbat bilan; Internet da parallel. */
    private String send(Transport t, String path) throws IOException {
        if (t != bt) {
            return t.get(path);
        }
        synchronized (t) {
            return t.get(path);
        }
    }

    /**
     * Yo'lni tanlab, bir martalik kod (nonce) oladi. Avto rejimda yo'l faqat shu yerda, buyruq yuborilishidan
     * oldin almashadi - shuning uchun hech narsa ikki marta bajarilmaydi.
     */
    private Transport connect(String[] nonce) throws IOException {
        if (mode != MODE_AUTO) {
            Transport t = transport(mode);
            nonce[0] = freshNonce(t);
            return t;
        }
        int first = link;
        StringBuffer why = new StringBuffer();
        for (int k = 0; k < 2; k++) {
            int w = k == 0 ? first : (first == MODE_BT ? MODE_NET : MODE_BT);
            if (w == MODE_NET && baseUrl == null) {
                continue; // server manzili kiritilmagan
            }
            String reason;
            try {
                Transport t = transport(w);
                nonce[0] = freshNonce(t);
                linked(w);
                return t;
            } catch (IOException e) {
                reason = String.valueOf(e.getMessage());
            } catch (SecurityException e) {
                reason = "ruxsat berilmadi";
            }
            why.append('\n').append(MODE_NAMES[w]).append(": ").append(reason);
        }
        throw new IOException(why.toString());
    }

    /** Avto rejimda ishlagan yo'l eslab qolinadi. */
    private void linked(int way) {
        if (link != way || !linkKnown) {
            boolean save = link != way;
            link = way;
            linkKnown = true;
            updateMenuTitle();
            if (save) {
                saveSettings();
            }
        }
    }

    /** Internet orqali ishlayotganda Redmi yaqinda ekanini jim tekshiradi: topilsa Bluetooth ga o'tadi (internet sarflanmaydi). */
    private void probeBt() {
        if (mode != MODE_AUTO || link == MODE_BT || btAddr.length() == 0 || probing) {
            return;
        }
        probing = true;
        new Thread(new Runnable() {
            public void run() {
                try {
                    freshNonce(transport(MODE_BT));
                    if (mode == MODE_AUTO) {
                        linked(MODE_BT);
                    }
                } catch (IOException e) {
                    // Redmi yaqinda emas - Internet da qolamiz
                } catch (RuntimeException e) {
                    // ruxsat berilmadi - Internet da qolamiz
                } finally {
                    probing = false;
                    closeBtLater();
                }
            }
        }).start();
    }

    /** Bluetooth ulanishini birozdan keyin yopadi: ketma-ket so'rovlar qayta ulanmasdan ketadi. */
    private void closeBtLater() {
        if (bt == null) {
            return;
        }
        synchronized (bgLock) {
            btUsedAt = System.currentTimeMillis();
            if (btCloser != null) {
                return;
            }
            btCloser = new Thread(new Runnable() {
                public void run() {
                    while (pause(1000)) {
                        synchronized (bgLock) {
                            if (System.currentTimeMillis() - btUsedAt >= btIdleMs) {
                                btCloser = null;
                                break;
                            }
                        }
                    }
                    closeBt();
                }
            });
            btCloser.start();
        }
    }

    private void closeBt() {
        BtApi b = bt;
        if (b != null) {
            synchronized (b) {
                b.close();
            }
        }
    }

    private String freshNonce(Transport t) throws IOException {
        String body = send(t, "/api/nonce");
        String nonce = PultCore.parseNonce(body);
        if (nonce == null) {
            throw new IOException(body != null && body.startsWith("ERR ") ? PultCore.errorText(body) : "server javob bermadi");
        }
        return nonce;
    }

    private synchronized String takeNonce() {
        String n = System.currentTimeMillis() - readyAt < NONCE_MS ? readyNonce : null;
        readyNonce = null;
        return n;
    }

    private synchronized void keepNonce(String n) {
        if (n != null) {
            readyNonce = n;
            readyAt = System.currentTimeMillis();
        }
    }

    /**
     * Tez so'rov: server har javobda keyingi nonce ni ham beradi (r=1), shuning uchun ikkinchi so'rov kerak emas.
     * Faqat jonli pult, musiqa va kuzatuv uchun (nonce eskirgan bo'lsa imzo rad etiladi va bir marta qaytariladi).
     */
    private String fastRun(String id, String arg) throws IOException {
        String[] nonce = {takeNonce()};
        boolean cached = nonce[0] != null;
        String r;
        if (!cached) {
            r = signedRun(connect(nonce), id, arg, nonce[0]);
        } else {
            try {
                r = signedRun(transport(way()), id, arg, nonce[0]);
            } catch (IOException e) {
                if (mode != MODE_AUTO || !harmless(id, arg)) {
                    throw e;
                }
                r = signedRun(connect(nonce), id, arg, nonce[0]); // aloqa uzildi: boshqa yo'ldan
            }
            if (r != null && r.startsWith("ERR PIN")) {
                r = signedRun(connect(nonce), id, arg, nonce[0]);
            }
        }
        keepNonce(PultCore.chainNonce(r));
        return PultCore.chainBody(r);
    }

    /** Takrorlansa ham hech narsani o'zgartirmaydigan so'rovlar. */
    private static boolean harmless(String id, String arg) {
        return ID_WEB.equals(id) || ID_WATCH.equals(id) || ID_LIVE.equals(id) && arg.startsWith("look")
                || ID_MUSIC.equals(id) && "info".equals(arg);
    }

    private String signedRun(Transport t, String id, String arg, String nonce) throws IOException {
        String url = PultCore.runUrl("", id, arg, nonce, PultCore.sign(pin, nonce, id, arg));
        return send(t, new StringBuffer(url).append("&r=1").toString());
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
        if (kind == TASK_PING && mode == MODE_AUTO) {
            link = MODE_BT; // "Tekshirish" da avval Bluetooth sinaladi
        }
        String[] nonce = new String[1];
        Transport t = connect(nonce);
        if (kind == TASK_PING) {
            return send(t, "/api/ping");
        }
        if (kind == TASK_LIST) {
            String list = send(t, PultCore.listUrl("", nonce[0], PultCore.sign(pin, nonce[0], "list", "")));
            probeBt();
            return list;
        }
        String sig = PultCore.sign(pin, nonce[0], cmd[0], arg);
        return send(t, PultCore.runUrl("", cmd[0], arg, nonce[0], sig));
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
        } else if (kind == TASK_IMAGE && lastImage != null && !photo) {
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
            btList.append("+ Qidirish", null);
            btList.append("+ Manzilni yozish", null);
            if (btDevices.size() == 0 && kind == TASK_INQUIRY) {
                showError("Redmi ko'rinmadi. Redmi da PultKoprik > Ko'rinadigan qilish ni bosing, keyin Qidirish. "
                        + "Bo'lmasa: Manzilni yozish.", btList);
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
            photo = false;
            showImage(body, back);
        } else if (kind == TASK_AI) {
            addChat("AI", PultCore.stripCode(PultCore.okPayload(body)));
            display.setCurrent(aiForm);
        } else if (kind == TASK_SUGGEST) {
            showSuggestions(body);
        } else if (kind == TASK_NOTIF) {
            showNotifs(body);
        } else if (kind == TASK_PING) {
            if (PultCore.isOk(body)) {
                String t = mode == MODE_SMS ? PultCore.okPayload(body) : body.trim();
                showInfo(new StringBuffer("Ulanish bor (").append(MODE_NAMES[way()]).append("):\n").append(t).toString(), menuList);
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
            if (PultCore.isOk(body) && PultCore.hasImage(PultCore.okPayload(body))) {
                photo = true;
                showImage(body, back);
                return;
            }
            if (PultCore.isOk(body)) {
                String t = PultCore.stripCode(PultCore.okPayload(body)).trim();
                resultText.setText(t.length() == 0 ? "Bajarildi." : t);
            } else {
                resultText.setText(new StringBuffer("XATO: ").append(PultCore.errorText(body)).toString());
            }
            display.setCurrent(resultForm);
        }
    }

    private static Image decodeImage(byte[] data) {
        if (data == null || data.length == 0) {
            return null;
        }
        try {
            return Image.createImage(data, 0, data.length);
        } catch (RuntimeException e) {
            return null;
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    private void showImage(String body, Displayable back) {
        byte[] data = PultCore.imageFromPayload(PultCore.okPayload(body));
        Image img = decodeImage(data);
        if (img == null) {
            showError("Rasm kelmadi (Redmi ekrani yoniqmi?)", back);
            return;
        }
        lastImage = img;
        imageCanvas.setTitle(photo ? lastCmd[1] : "Ekran rasmi");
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
                Displayable cur = display.getCurrent();
                if (cur == null || cur == menuList || cur instanceof Alert) { // boshqa oyna ochilgan bo'lsa xalaqit bermaydi
                    startTask(TASK_LIST, null, "");
                }
            }
        }).start();
    }

    // ---------------- saqlash (RMS) ----------------
    // 1: sozlamalar, 2: oxirgi ro'yxat, 3: SMS hisoblagichi, 4: oxirgi argumentlar, 5: kuzatuv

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
            if (rs.getNumRecords() >= 5) {
                byte[] b = rs.getRecord(5);
                watchOn = b != null && b.length == 1 && b[0] == 1;
            }
        } catch (RecordStoreException e) {
            baseUrl = null;
        } finally {
            closeQuietly(rs);
        }
        webCanvas.setBig(bigFont);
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
            mode = (m >= MODE_NET && m <= MODE_AUTO) ? m : MODE_AUTO;
            btAddr = in.readUTF();
            btName = in.readUTF();
            smsNumber = in.readUTF();
            // v2.1 gacha Avto yo'q edi: eski tanlov birinchi yo'l bo'lib qoladi, ikkinchisi zaxira
            if (mode != MODE_SMS && mode != MODE_AUTO) {
                link = mode;
                if (in.available() == 0) {
                    mode = MODE_AUTO;
                }
            }
            if (in.readInt() >= SETTINGS_VERSION) {
                link = in.readInt() == MODE_NET ? MODE_NET : MODE_BT;
                bigFont = in.readBoolean();
            }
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
            out.writeInt(SETTINGS_VERSION);
            out.writeInt(link);
            out.writeBoolean(bigFont);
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

    private void saveWatch() {
        putRecord(5, new byte[] {(byte) (watchOn ? 1 : 0)});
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
