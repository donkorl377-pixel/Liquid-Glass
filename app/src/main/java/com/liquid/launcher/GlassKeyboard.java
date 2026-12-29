package com.liquid.launcher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * A glass keyboard with word suggestions and emojis. Suggestions come from a list built in here and the
 * few letters before the cursor; nothing typed is saved or sent anywhere.
 */
public class GlassKeyboard extends InputMethodService {
    private static final String SHIFT = "\u21E7", DELETE = "\u232B", ENTER = "\u23CE",
            SWITCH = "\uD83C\uDF10", SYMBOLS = "?123", LETTERS = "ABC", SPACE = " ",
            MORE = "=\\<", MATHS = "\u2211\u2192", CLEAR = "\u25A3",
            EMOJI = "\u263A\uFE0F";
    private static final String[] NUMBERS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    private static final String[][] ABC = {
            NUMBERS,
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l"},
            {SHIFT, "z", "x", "c", "v", "b", "n", "m", DELETE},
            {SYMBOLS, SWITCH, EMOJI, "\u025B", SPACE, ",", ".", "\u0254", ENTER}};
    private static final String[][] SIGNS = {
            NUMBERS,
            {"@", "#", "\u20B5", "_", "&", "-", "+", "(", ")", "/"},
            {"*", "\"", "'", ":", ";", "!", "?", "=", "%", "|"},
            {MORE, "<", ">", "[", "]", "{", "}", "~", DELETE},
            {LETTERS, SWITCH, ",", SPACE, ".", CLEAR, ENTER}};
    private static final String[][] EXTRA = {
            {"$", "\u00A3", "\u20AC", "\u00A5", "\u20A6", "\u00A2", "\u20B9", "\u20A9", "\u20BF", "\\"},
            {"^", "\u00B0", "`", "\u2022", "\u00B7", "\u00B6", "\u00A7", "\u00A9", "\u00AE", "\u2122"},
            {"\u00AB", "\u00BB", "\u201C", "\u201D", "\u2018", "\u2019", "\u2026", "\u2013", "\u2014", "\u00BF"},
            {MATHS, "\u00A1", "\u2116", "\u2105", "\u2020", "\u2021", "\u203B", "\u00A4", DELETE},
            {LETTERS, SWITCH, SYMBOLS, SPACE, ".", CLEAR, ENTER}};
    private static final String[][] SHAPES = {
            {"+", "\u2212", "\u00D7", "\u00F7", "=", "\u2260", "\u2248", "\u2264", "\u2265", "\u00B1"},
            {"\u221A", "\u03C0", "\u221E", "\u2211", "\u2206", "\u00B5", "\u00BD", "\u00BC", "\u00BE", "\u2030"},
            {"\u2190", "\u2191", "\u2192", "\u2193", "\u2194", "\u21D2", "\u00B2", "\u00B3", "\u2713", "\u2717"},
            {SYMBOLS, "\u2605", "\u2606", "\u2665", "\u2661", "\u266A", "\u263A", "\u2600", DELETE},
            {LETTERS, SWITCH, MORE, SPACE, ".", CLEAR, ENTER}};

    /** Everyday words, the commonest first. */
    private static final String[] WORDS = (
            "the to I you and a it is in that of me my for " +
            "on this be have not are was so with do we but can just " +
            "your at what no he if all like get know good will how up " +
            "out go about now one they she time yes going when there from or " +
            "see love think come some don't want then got her him them has would " +
            "because am it's i'm well right here today okay thank thanks please hello morning " +
            "night day home back way more make need work tell call send money phone " +
            "tomorrow yesterday later soon again still really very much many little big new old " +
            "first last also only even over after before never always sometimes sorry welcome friend " +
            "friends family mother father brother sister baby people man woman boy girl school church " +
            "market house room car bus road food water rice eat drink sleep wake walk " +
            "run play game watch look listen hear say said talk speak ask answer give " +
            "take bring buy sell pay price help wait stop start finish open close read " +
            "write message chat video picture photo music song movie news week month year hour " +
            "minute Monday Tuesday Wednesday Thursday Friday Saturday Sunday January February March April June July " +
            "August September October November December Christmas birthday happy sad fine great nice cool hot " +
            "cold best better bad beautiful sweet dear bro sis boss sir madam doing coming " +
            "leaving waiting working playing looking calling sending trying thinking feeling getting making taking saying " +
            "telling asking where why who which whose could should must might may shall did " +
            "does done been being were had having than too off down into onto through " +
            "around between under above near far inside outside left next same other another each " +
            "every both few most such own any anything something nothing everything someone anyone everyone " +
            "nobody somewhere anywhere enough almost already yet ever since until while during without within " +
            "against together alone maybe perhaps probably sure certainly actually basically exactly finally suddenly quickly " +
            "slowly early late ready busy free full empty easy hard difficult important different possible " +
            "impossible true false real safe strong weak long short high low young able keep " +
            "let put set find found feel leave seem try use used mean meant show " +
            "turn move live believe hold happen include continue learn change lead understand follow create " +
            "remember consider appear serve die build stay fall cut reach kill remain suggest raise " +
            "pass require report decide pull return explain hope develop carry break receive agree support " +
            "hit produce cover catch draw choose cause point allow meet begin forget lose miss " +
            "enjoy share visit travel drive fly swim dance sing cook clean wash study teach " +
            "pray smile laugh cry number name address email password account bank office business job " +
            "company meeting project team class teacher student exam result lesson book paper pen computer " +
            "laptop internet network data app update download upload install settings screen button keyboard launcher " +
            "wallpaper theme camera battery charger light dark colour color red blue green black white " +
            "yellow weather rain sun hospital doctor medicine health sick pain rest town city village " +
            "country world Ghana Accra Kumasi Akwaaba chale medaase ").split(" ");
    /** What often comes next. */
    private static final String[][] FOLLOW = {
            {"i", "am will have"},
            {"you", "are can will"},
            {"good", "morning night afternoon"},
            {"thank", "you God"},
            {"thanks", "for a so"},
            {"how", "are is much"},
            {"i'm", "going fine on"},
            {"happy", "birthday new Sunday"},
            {"see", "you me the"},
            {"are", "you we they"},
            {"to", "be the see"},
            {"can", "you I we"},
            {"my", "friend phone name"},
            {"the", "same best day"},
            {"what", "is are time"},
            {"on", "the my it"},
            {"do", "you not it"},
            {"love", "you it this"},
            {"please", "send help call"},
            {"am", "coming fine going"},
            {"will", "be call send"},
            {"call", "me you him"},
            {"send", "me it the"},
            {"in", "the a my"},
            {"going", "to home out"},
            {"want", "to a the"},
            {"need", "to a your"},
            {"have", "a you been"},
            {"be", "there home careful"},
            {"it", "is was will"},
            {"is", "the it not"},
            {"we", "are will can"}};

    private static final String[] TABS = {"\uD83D\uDE00", "\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDC36", "\uD83C\uDF54", "\u26BD", "\uD83D\uDE97"};
    private static final String[] FACES = {
            "\uD83D\uDE00 \uD83D\uDE03 \uD83D\uDE04 \uD83D\uDE01 \uD83D\uDE06 \uD83D\uDE05 \uD83E\uDD23 \uD83D\uDE02 \uD83D\uDE42 \uD83D\uDE43 \uD83D\uDE09 \uD83D\uDE0A \uD83D\uDE07 \uD83E\uDD70 \uD83D\uDE0D \uD83E\uDD29 \uD83D\uDE18 \uD83D\uDE17 \uD83D\uDE1A \uD83D\uDE0B \uD83D\uDE1B \uD83D\uDE1C \uD83E\uDD2A \uD83D\uDE1D \uD83E\uDD11 \uD83E\uDD17 \uD83E\uDD2D \uD83E\uDD2B \uD83E\uDD14 \uD83E\uDD10 \uD83E\uDD28 \uD83D\uDE10 \uD83D\uDE11 \uD83D\uDE36 \uD83D\uDE0F \uD83D\uDE12 \uD83D\uDE44 \uD83D\uDE2C \uD83D\uDE0C \uD83D\uDE14 \uD83D\uDE2A \uD83E\uDD24 \uD83D\uDE34 \uD83D\uDE37 \uD83E\uDD12 \uD83E\uDD15 \uD83E\uDD22 \uD83E\uDD2E \uD83E\uDD27 \uD83E\uDD75 \uD83E\uDD76 \uD83E\uDD74 \uD83D\uDE35 \uD83E\uDD2F \uD83E\uDD20 \uD83E\uDD73 \uD83D\uDE0E \uD83E\uDD13 \uD83E\uDDD0 \uD83D\uDE15 \uD83D\uDE1F \uD83D\uDE41 \uD83D\uDE2E \uD83D\uDE2F \uD83D\uDE32 \uD83D\uDE33 \uD83E\uDD7A \uD83D\uDE26 \uD83D\uDE27 \uD83D\uDE28 \uD83D\uDE30 \uD83D\uDE25 \uD83D\uDE22 \uD83D\uDE2D \uD83D\uDE31 \uD83D\uDE16 \uD83D\uDE23 \uD83D\uDE1E \uD83D\uDE13 \uD83D\uDE29 \uD83D\uDE2B \uD83E\uDD71 \uD83D\uDE24 \uD83D\uDE21 \uD83D\uDE20 \uD83E\uDD2C \uD83D\uDE08 \uD83D\uDC7F \uD83D\uDC80 \uD83D\uDCA9 \uD83E\uDD21 \uD83D\uDC7B \uD83D\uDC7D \uD83E\uDD16",
            "\uD83D\uDC4D \uD83D\uDC4E \uD83D\uDC4C \u270C\uFE0F \uD83E\uDD1E \uD83E\uDD1F \uD83E\uDD18 \uD83E\uDD19 \uD83D\uDC48 \uD83D\uDC49 \uD83D\uDC46 \uD83D\uDC47 \u261D\uFE0F \u270B \uD83E\uDD1A \uD83D\uDD90\uFE0F \uD83D\uDD96 \uD83D\uDC4B \uD83D\uDC4F \uD83D\uDE4C \uD83D\uDC50 \uD83E\uDD32 \uD83E\uDD1D \uD83D\uDE4F \u270D\uFE0F \uD83D\uDCAA \uD83D\uDC40 \uD83D\uDC41\uFE0F \uD83D\uDC45 \uD83D\uDC44 \uD83D\uDC76 \uD83E\uDDD2 \uD83D\uDC66 \uD83D\uDC67 \uD83E\uDDD1 \uD83D\uDC68 \uD83D\uDC69 \uD83E\uDDD3 \uD83D\uDC74 \uD83D\uDC75 \uD83D\uDE4D \uD83D\uDE4E \uD83D\uDE45 \uD83D\uDE46 \uD83D\uDC81 \uD83D\uDE4B \uD83D\uDE47 \uD83E\uDD26 \uD83E\uDD37 \uD83D\uDC6E \uD83D\uDC77 \uD83E\uDD34 \uD83D\uDC78 \uD83E\uDD35 \uD83D\uDC70 \uD83E\uDD30 \uD83C\uDF85 \uD83D\uDEB6 \uD83C\uDFC3 \uD83D\uDC83 \uD83D\uDD7A",
            "\u2764\uFE0F \uD83E\uDDE1 \uD83D\uDC9B \uD83D\uDC9A \uD83D\uDC99 \uD83D\uDC9C \uD83D\uDDA4 \uD83E\uDD0D \uD83E\uDD0E \uD83D\uDC94 \u2763\uFE0F \uD83D\uDC95 \uD83D\uDC9E \uD83D\uDC93 \uD83D\uDC97 \uD83D\uDC96 \uD83D\uDC98 \uD83D\uDC9D \uD83D\uDC9F \uD83D\uDC8B \uD83D\uDCAF \uD83D\uDCA2 \uD83D\uDCA5 \uD83D\uDCAB \uD83D\uDCA6 \uD83D\uDCA8 \uD83D\uDCAC \uD83D\uDCAD \uD83D\uDCA4 \u2728 \u2B50 \uD83C\uDF1F \uD83D\uDD25 \uD83C\uDF89 \uD83C\uDF8A \uD83C\uDF88 \uD83C\uDF81 \uD83C\uDF82 \uD83C\uDFC6 \uD83E\uDD47 \u2705 \u274C \u2753 \u2757 \u26A0\uFE0F \uD83D\uDD14 \uD83C\uDFB5 \uD83C\uDFB6",
            "\uD83D\uDC36 \uD83D\uDC31 \uD83D\uDC2D \uD83D\uDC39 \uD83D\uDC30 \uD83E\uDD8A \uD83D\uDC3B \uD83D\uDC3C \uD83D\uDC28 \uD83D\uDC2F \uD83E\uDD81 \uD83D\uDC2E \uD83D\uDC37 \uD83D\uDC38 \uD83D\uDC35 \uD83D\uDE48 \uD83D\uDE49 \uD83D\uDE4A \uD83D\uDC14 \uD83D\uDC27 \uD83D\uDC26 \uD83D\uDC24 \uD83E\uDD86 \uD83E\uDD85 \uD83E\uDD89 \uD83D\uDC3A \uD83D\uDC17 \uD83D\uDC34 \uD83E\uDD84 \uD83D\uDC1D \uD83D\uDC1B \uD83E\uDD8B \uD83D\uDC0C \uD83D\uDC1E \uD83D\uDC22 \uD83D\uDC0D \uD83D\uDC19 \uD83E\uDD80 \uD83D\uDC20 \uD83D\uDC1F \uD83D\uDC2C \uD83D\uDC33 \uD83D\uDC0A \uD83D\uDC18 \uD83E\uDD92 \uD83C\uDF35 \uD83C\uDF32 \uD83C\uDF33 \uD83C\uDF34 \uD83C\uDF31 \uD83C\uDF3F \uD83C\uDF40 \uD83C\uDF37 \uD83C\uDF39 \uD83C\uDF3A \uD83C\uDF38 \uD83C\uDF3C \uD83C\uDF3B \uD83C\uDF1E \uD83C\uDF19 \u26C5 \uD83C\uDF27\uFE0F \u26A1 \uD83C\uDF08",
            "\uD83C\uDF4F \uD83C\uDF4E \uD83C\uDF50 \uD83C\uDF4A \uD83C\uDF4B \uD83C\uDF4C \uD83C\uDF49 \uD83C\uDF47 \uD83C\uDF53 \uD83C\uDF48 \uD83C\uDF52 \uD83C\uDF51 \uD83E\uDD6D \uD83C\uDF4D \uD83E\uDD65 \uD83E\uDD5D \uD83C\uDF45 \uD83E\uDD51 \uD83C\uDF46 \uD83E\uDD54 \uD83E\uDD55 \uD83C\uDF3D \uD83C\uDF36\uFE0F \uD83E\uDD52 \uD83E\uDD6C \uD83E\uDD5C \uD83C\uDF5E \uD83E\uDD50 \uD83E\uDD56 \uD83E\uDDC0 \uD83E\uDD5A \uD83C\uDF73 \uD83E\uDD5E \uD83E\uDD53 \uD83C\uDF57 \uD83C\uDF56 \uD83C\uDF2D \uD83C\uDF54 \uD83C\uDF5F \uD83C\uDF55 \uD83E\uDD6A \uD83C\uDF2E \uD83C\uDF2F \uD83E\uDD57 \uD83C\uDF5D \uD83C\uDF5C \uD83C\uDF72 \uD83C\uDF5B \uD83C\uDF63 \uD83C\uDF64 \uD83C\uDF5A \uD83C\uDF66 \uD83C\uDF69 \uD83C\uDF6A \uD83C\uDF82 \uD83C\uDF70 \uD83C\uDF6B \uD83C\uDF6C \uD83C\uDF6D \uD83C\uDF6F \uD83E\uDD5B \u2615 \uD83C\uDF75 \uD83E\uDD64",
            "\u26BD \uD83C\uDFC0 \uD83C\uDFC8 \u26BE \uD83C\uDFBE \uD83C\uDFD0 \uD83C\uDFC9 \uD83C\uDFB1 \uD83C\uDFD3 \uD83C\uDFF8 \uD83E\uDD45 \uD83C\uDFD2 \uD83C\uDFD1 \uD83C\uDFCF \u26F3 \uD83C\uDFF9 \uD83C\uDFA3 \uD83E\uDD4A \uD83E\uDD4B \uD83C\uDFBD \uD83D\uDEF9 \u26F8\uFE0F \uD83C\uDFBF \uD83C\uDFC2 \uD83C\uDFCB\uFE0F \uD83E\uDD38 \u26F9\uFE0F \uD83E\uDD3A \uD83C\uDFCA \uD83D\uDEB4 \uD83C\uDFC6 \uD83E\uDD47 \uD83E\uDD48 \uD83E\uDD49 \uD83C\uDFC5 \uD83C\uDFAB \uD83C\uDFAA \uD83C\uDFAD \uD83C\uDFA8 \uD83C\uDFAC \uD83C\uDFA4 \uD83C\uDFA7 \uD83C\uDFBC \uD83C\uDFB9 \uD83E\uDD41 \uD83C\uDFB7 \uD83C\uDFBA \uD83C\uDFB8 \uD83C\uDFBB \uD83C\uDFB2 \uD83C\uDFAF \uD83C\uDFB3 \uD83C\uDFAE \uD83E\uDDE9",
            "\uD83D\uDE97 \uD83D\uDE95 \uD83D\uDE99 \uD83D\uDE8C \uD83D\uDE8E \uD83C\uDFCE\uFE0F \uD83D\uDE93 \uD83D\uDE91 \uD83D\uDE92 \uD83D\uDE9A \uD83D\uDE9B \uD83D\uDE9C \uD83D\uDEF5 \uD83C\uDFCD\uFE0F \uD83D\uDEB2 \uD83D\uDEA8 \uD83D\uDE86 \uD83D\uDE87 \u2708\uFE0F \uD83D\uDE80 \uD83D\uDEF8 \uD83D\uDE81 \u26F5 \uD83D\uDEA4 \uD83D\uDEA2 \u2693 \u26FD \uD83D\uDEA6 \uD83D\uDDFA\uFE0F \uD83D\uDDFD \uD83C\uDFF0 \uD83C\uDFEF \uD83C\uDFDF\uFE0F \uD83C\uDFA1 \uD83C\uDFA2 \uD83C\uDFD6\uFE0F \uD83C\uDFDD\uFE0F \u26F0\uFE0F \uD83C\uDFD5\uFE0F \uD83C\uDFE0 \uD83C\uDFE1 \uD83C\uDFE2 \uD83C\uDFE5 \uD83C\uDFE6 \uD83C\uDFE8 \uD83C\uDFEA \uD83C\uDFEB \u26EA \uD83D\uDD4C \uD83D\uDCF1 \uD83D\uDCBB \u231A \uD83D\uDCF7 \uD83D\uDCA1 \uD83D\uDD0B \uD83D\uDCB0 \uD83D\uDCB5 \uD83D\uDCDA \u270F\uFE0F \uD83D\uDCCC \uD83D\uDD11 \uD83D\uDD12 \u23F0"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout board;
    /** 0 letters, 1 signs, 2 more signs, 3 maths and shapes, 4 emojis. */
    private int page, faces;
    private final TextView[] hints = new TextView[3];
    private LinearLayout strip;
    /** Off for passwords and numbers. */
    private boolean suggesting = true;
    private boolean shifted, caps;
    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
            handler.postDelayed(this, 60);
        }
    };

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public View onCreateInputView() {
        board = new LinearLayout(this);
        board.setOrientation(LinearLayout.VERTICAL);
        board.setPadding(dp(3), dp(6), dp(3), dp(10));
        draw();
        return board;
    }

    /** Whether the keys are clear glass or tinted. Either way the app moves up to stay in view. */
    private boolean floating() {
        return getSharedPreferences("keyboard", Context.MODE_PRIVATE).getBoolean("clear", true);
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    private void glassWindow() {
        android.view.Window window = getWindow().getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        if (android.os.Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(false);
        if (android.os.Build.VERSION.SDK_INT >= 21) window.setNavigationBarColor(Color.TRANSPARENT);
        // The thinnest film of glass, so the keys read over anything.
        GradientDrawable film = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                floating() ? new int[]{0x22FFFFFF, 0x55101828} : new int[]{0x66304060, 0x99101828});
        film.setCornerRadii(new float[]{dp(18), dp(18), dp(18), dp(18), 0, 0, 0, 0});
        film.setStroke(dp(1), 0x66FFFFFF);
        board.setBackground(film);
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        int kind = info.inputType & EditorInfo.TYPE_MASK_CLASS;
        page = kind == EditorInfo.TYPE_CLASS_NUMBER || kind == EditorInfo.TYPE_CLASS_PHONE ? 1 : 0;
        shifted = caps = false;
        int variation = info.inputType & EditorInfo.TYPE_MASK_VARIATION;
        boolean secret = kind == EditorInfo.TYPE_CLASS_TEXT && (variation == 0x80 || variation == 0x90 || variation == 0xE0);
        suggesting = !secret && (kind == EditorInfo.TYPE_CLASS_TEXT || kind == 0);
        if (board != null) draw();
    }

    @Override
    public void onFinishInputView(boolean finishing) {
        handler.removeCallbacks(repeat);
        super.onFinishInputView(finishing);
    }

    private void draw() {
        board.removeAllViews();
        glassWindow();
        strip = null;
        if (page == 4) {
            emojis();
            return;
        }
        if (suggesting && page == 0) {
            strip = new LinearLayout(this);
            for (int i = 0; i < 3; i++) {
                hints[i] = new TextView(this);
                hints[i].setTextColor(Color.WHITE);
                hints[i].setTextSize(17);
                hints[i].setGravity(Gravity.CENTER);
                hints[i].setSingleLine(true);
                hints[i].setShadowLayer(dp(3), 0, dp(1), 0xEE000000);
                final TextView hint = hints[i];
                hint.setOnClickListener(v -> take(hint.getText().toString()));
                strip.addView(hint, new LinearLayout.LayoutParams(0, dp(38), 1));
            }
            board.addView(strip);
            suggest();
        }
        for (String[] keys : page == 0 ? ABC : page == 1 ? SIGNS : page == 2 ? EXTRA : SHAPES) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER);
            for (String key : keys) {
                float weight = key.equals(SPACE) ? 3.5f
                        : key.equals(SHIFT) || key.equals(DELETE) || key.equals(ENTER)
                        || key.equals(SYMBOLS) || key.equals(LETTERS) || key.equals(MORE) || key.equals(MATHS) ? 1.4f : 1;
                row.addView(key(key), new LinearLayout.LayoutParams(0, dp(keys == NUMBERS ? 40 : 48), weight));
            }
            board.addView(row);
        }
    }

    /** The word being typed, just before the cursor. */
    private String[] around() {
        InputConnection field = getCurrentInputConnection();
        CharSequence before = field == null ? null : field.getTextBeforeCursor(48, 0);
        String all = before == null ? "" : before.toString();
        int from = all.length();
        while (from > 0 && (Character.isLetter(all.charAt(from - 1)) || all.charAt(from - 1) == '\'')) from--;
        String typed = all.substring(from), rest = all.substring(0, from).trim();
        int space = Math.max(rest.lastIndexOf(' '), rest.lastIndexOf('\n'));
        return new String[]{typed, rest.substring(space + 1)};
    }

    private void suggest() {
        if (strip == null) return;
        String[] now = around();
        String typed = now[0], low = typed.toLowerCase();
        List<String> found = new ArrayList<>();
        if (typed.isEmpty()) {
            for (String[] pair : FOLLOW) if (pair[0].equalsIgnoreCase(now[1])) for (String word : pair[1].split(" ")) found.add(word);
            if (found.isEmpty()) {
                found.add("I");
                found.add("the");
                found.add("you");
            }
        } else {
            // What was typed comes first, so it can always be kept as it is.
            found.add(typed);
            for (String word : WORDS) {
                if (found.size() >= 3) break;
                if (word.toLowerCase().startsWith(low) && !word.equalsIgnoreCase(typed)) {
                    found.add(Character.isUpperCase(typed.charAt(0))
                            ? Character.toUpperCase(word.charAt(0)) + word.substring(1) : word);
                }
            }
        }
        // The likeliest sits in the middle.
        int[] order = typed.isEmpty() ? new int[]{1, 0, 2} : new int[]{0, 1, 2};
        for (int i = 0; i < 3; i++) hints[order[i]].setText(i < found.size() ? found.get(i) : "");
    }

    /** Puts a suggestion in place of the half-typed word. */
    private void take(String word) {
        InputConnection field = getCurrentInputConnection();
        if (field == null || word.isEmpty()) return;
        String typed = around()[0];
        if (!typed.isEmpty()) field.deleteSurroundingText(typed.length(), 0);
        field.commitText(word + " ", 1);
        suggest();
    }

    @Override
    public void onUpdateSelection(int oldStart, int oldEnd, int start, int end, int from, int to) {
        super.onUpdateSelection(oldStart, oldEnd, start, end, from, to);
        suggest();
    }

    private void emojis() {
        LinearLayout tabs = new LinearLayout(this);
        for (int i = 0; i < TABS.length; i++) {
            final int which = i;
            TextView tab = new TextView(this);
            tab.setText(TABS[i]);
            tab.setTextSize(20);
            tab.setGravity(Gravity.CENTER);
            if (i == faces) tab.setBackgroundColor(0x55FFFFFF);
            tab.setOnClickListener(v -> {
                faces = which;
                draw();
            });
            tabs.addView(tab, new LinearLayout.LayoutParams(0, dp(40), 1));
        }
        board.addView(tabs);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        String[] all = FACES[faces].split(" ");
        for (int from = 0; from < all.length; from += 8) {
            LinearLayout row = new LinearLayout(this);
            for (int i = from; i < from + 8; i++) {
                final String face = i < all.length ? all[i] : "";
                TextView t = new TextView(this);
                t.setText(face);
                t.setTextColor(Color.WHITE);
                t.setTextSize(26);
                t.setGravity(Gravity.CENTER);
                if (!face.isEmpty()) t.setOnClickListener(v -> {
                    InputConnection field = getCurrentInputConnection();
                    if (field != null) field.commitText(face, 1);
                });
                row.addView(t, new LinearLayout.LayoutParams(0, dp(46), 1));
            }
            grid.addView(row);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(grid);
        board.addView(scroll, new LinearLayout.LayoutParams(-1, dp(190)));
        LinearLayout row = new LinearLayout(this);
        for (String key : new String[]{LETTERS, SPACE, DELETE, ENTER}) {
            row.addView(key(key), new LinearLayout.LayoutParams(0, dp(48), key.equals(SPACE) ? 3 : 1.3f));
        }
        board.addView(row);
    }

    private View key(final String key) {
        TextView t = new TextView(this);
        String shown = key.equals(SPACE) ? "space" : key;
        if ((shifted || caps) && page == 0 && key.length() == 1) shown = shown.toUpperCase();
        if (key.equals(SHIFT) && caps) shown = "\u21EA";
        t.setText(shown);
        t.setTextColor(Color.WHITE);
        t.setTextSize(key.equals(SPACE) || key.equals(SYMBOLS) || key.equals(LETTERS) || key.equals(MORE)
                || key.equals(MATHS) ? 14 : 20);
        // A dark edge round each letter keeps it readable over pale pages.
        t.setShadowLayer(dp(3), 0, dp(1), 0xEE000000);
        t.setGravity(Gravity.CENTER);
        boolean lit = key.equals(SHIFT) && (shifted || caps);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                lit ? new int[]{0xAAFFFFFF, 0x66FFFFFF} : new int[]{0x2EFFFFFF, 0x12000000});
        glass.setCornerRadius(dp(10));
        glass.setStroke(dp(1), 0x88FFFFFF);
        t.setBackground(new android.graphics.drawable.InsetDrawable(glass, dp(2), dp(3), dp(2), dp(3)));
        t.setOnTouchListener((v, e) -> {
            int action = e.getAction();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setAlpha(.55f);
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (key.equals(DELETE)) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
                    handler.postDelayed(repeat, 400);
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.setAlpha(1);
                handler.removeCallbacks(repeat);
                if (action == MotionEvent.ACTION_UP && !key.equals(DELETE)) press(key);
            }
            return true;
        });
        return t;
    }

    private void press(String key) {
        InputConnection field = getCurrentInputConnection();
        if (key.equals(SHIFT)) {
            // Once for one capital, twice for all capitals, a third time for none.
            if (caps) caps = shifted = false;
            else if (shifted) caps = true;
            else shifted = true;
            draw();
        } else if (key.equals(SYMBOLS) || key.equals(LETTERS) || key.equals(MORE) || key.equals(MATHS)) {
            page = key.equals(LETTERS) ? 0 : key.equals(SYMBOLS) ? 1 : key.equals(MORE) ? 2 : 3;
            draw();
        } else if (key.equals(EMOJI)) {
            page = 4;
            draw();
        } else if (key.equals(CLEAR)) {
            // Switches between clear glass and tinted glass.
            getSharedPreferences("keyboard", Context.MODE_PRIVATE).edit().putBoolean("clear", !floating()).apply();
            draw();
        } else if (key.equals(SWITCH)) {
            ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker();
        } else if (key.equals(ENTER)) {
            EditorInfo info = getCurrentInputEditorInfo();
            int action = info == null ? 0 : info.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean plain = info == null || (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
                    || action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED;
            if (plain || field == null) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
            else field.performEditorAction(action);
        } else if (field != null) {
            field.commitText((shifted || caps) && page == 0 ? key.toUpperCase() : key, 1);
            suggest();
            if (shifted && !caps) {
                shifted = false;
                draw();
            }
        }
    }
}
