package com.liquid.launcher;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Locale;
import java.util.WeakHashMap;

/** Swaps the English words on each screen for the chosen language. */
class Lang {
    static final String[] NAMES = {"English", "Twi", "\u65E5\u672C\u8A9E", "Fran\u00E7ais",
            "Espa\u00F1ol", "\u4E2D\u6587"};
    private static final Locale PHONE = Locale.getDefault();
    private static final Locale[] LOCALES = {null, null, Locale.JAPAN, Locale.FRANCE,
            new Locale("es", "ES"), Locale.SIMPLIFIED_CHINESE};

    // English, Japanese, French, Spanish, Chinese
    private static final String[][] WORDS = {
            {"Good morning", "おはようございます", "Bonjour", "Buenos días", "早上好"},
            {"Good afternoon", "こんにちは", "Bon après-midi", "Buenas tardes", "下午好"},
            {"Good evening", "こんばんは", "Bonsoir", "Buenas noches", "晚上好"},
            {"Search", "検索", "Rechercher", "Buscar", "搜索"},
            {"Search apps or the web", "アプリやウェブを検索", "Rechercher des applis ou le web", "Buscar apps o en la web", "搜索应用或网页"},
            {"Swipe up to unlock", "上にスワイプしてロック解除", "Balayez vers le haut pour déverrouiller", "Desliza hacia arriba para desbloquear", "上滑解锁"},
            {"Clear all", "すべて消去", "Tout effacer", "Borrar todo", "全部清除"},
            {"Today!", "今日！", "Aujourd'hui !", "¡Hoy!", "就是今天！"},
            {"Tomorrow", "明日", "Demain", "Mañana", "明天"},
            {"Now Playing", "再生中", "En cours", "Sonando", "正在播放"},
            {"Done", "完了", "Terminé", "Listo", "完成"},
            {"Cancel", "キャンセル", "Annuler", "Cancelar", "取消"},
            {"OK", "OK", "OK", "Aceptar", "确定"},
            {"Save", "保存", "Enregistrer", "Guardar", "保存"},
            {"Apply", "適用", "Appliquer", "Aplicar", "应用"},
            {"Got it", "了解", "Compris", "Entendido", "知道了"},
            {"Rename", "名前を変更", "Renommer", "Cambiar nombre", "重命名"},
            {"Settings", "設定", "Paramètres", "Ajustes", "设置"},
            {"Appearance", "外観", "Apparence", "Apariencia", "外观"},
            {"Home screen", "ホーム画面", "Écran d'accueil", "Pantalla de inicio", "主屏幕"},
            {"Lock screen", "ロック画面", "Écran de verrouillage", "Pantalla de bloqueo", "锁屏"},
            {"Gestures", "ジェスチャー", "Gestes", "Gestos", "手势"},
            {"Icons", "アイコン", "Icônes", "Iconos", "图标"},
            {"Glass and motion", "ガラスと動き", "Verre et animations", "Cristal y movimiento", "玻璃与动效"},
            {"Privacy", "プライバシー", "Confidentialité", "Privacidad", "隐私"},
            {"System", "システム", "Système", "Sistema", "系统"},
            {"About", "このアプリについて", "À propos", "Acerca de", "关于"},
            {"Extras", "その他", "Suppléments", "Extras", "更多功能"},
            {"Voice", "音声", "Voix", "Voz", "语音"},
            {"Updates", "アップデート", "Mises à jour", "Actualizaciones", "更新"},
            {"Clock", "時計", "Horloge", "Reloj", "时钟"},
            {"Keyboard", "キーボード", "Clavier", "Teclado", "键盘"},
            {"Setup", "セットアップ", "Configuration", "Configuración", "设置向导"},
            {"Switch launcher", "ランチャーの切り替え", "Changer de lanceur", "Cambiar de launcher", "切换启动器"},
            {"Use Liquid Launcher", "Liquid Launcherを使う", "Utiliser Liquid Launcher", "Usar Liquid Launcher", "使用 Liquid Launcher"},
            {"Switch back to the phone's launcher", "元のランチャーに戻す", "Revenir au lanceur du téléphone", "Volver al launcher del teléfono", "切换回手机自带桌面"},
            {"Pick the launcher you want", "使いたいランチャーを選んでください", "Choisissez le lanceur voulu", "Elige el launcher que quieras", "请选择要使用的启动器"},
            {"1. Turn on Liquid Glass Keyboard", "1. ガラスキーボードをオンにする", "1. Activer le clavier Liquid Glass", "1. Activar el teclado de cristal", "1. 启用液态玻璃键盘"},
            {"2. Choose your keyboard", "2. キーボードを選ぶ", "2. Choisir votre clavier", "2. Elegir tu teclado", "2. 选择键盘"},
            {"Theme", "テーマ", "Thème", "Tema", "主题"},
            {"Accent colour", "アクセントカラー", "Couleur d'accent", "Color de acento", "强调色"},
            {"Accent from wallpaper", "壁紙から色を取る", "Couleur d'après le fond d'écran", "Color según el fondo", "从壁纸取色"},
            {"Auto day and night", "昼夜自動", "Jour et nuit auto", "Día y noche automático", "自动昼夜"},
            {"Follow phone", "端末に合わせる", "Comme le téléphone", "Como el teléfono", "跟随系统"},
            {"Light", "ライト", "Clair", "Claro", "浅色"},
            {"Dark", "ダーク", "Sombre", "Oscuro", "深色"},
            {"Clock style", "時計のスタイル", "Style d'horloge", "Estilo de reloj", "时钟样式"},
            {"Font (home screen)", "フォント（ホーム画面）", "Police (écran d'accueil)", "Fuente (inicio)", "字体（主屏幕）"},
            {"Live effect", "ライブエフェクト", "Effet animé", "Efecto en vivo", "动态特效"},
            {"Tablet mode", "タブレットモード", "Mode tablette", "Modo tableta", "平板模式"},
            {"Automatic", "自動", "Automatique", "Automático", "自动"},
            {"On", "オン", "Activé", "Activado", "开"},
            {"Off", "オフ", "Désactivé", "Desactivado", "关"},
            {"None", "なし", "Aucun", "Ninguno", "无"},
            {"Nothing", "何もしない", "Rien", "Nada", "无操作"},
            {"Dock style", "ドックのスタイル", "Style du dock", "Estilo del dock", "程序坞样式"},
            {"Floating", "フローティング", "Flottant", "Flotante", "悬浮"},
            {"Full width", "全幅", "Pleine largeur", "Ancho completo", "全宽"},
            {"Hidden", "非表示", "Masqué", "Oculto", "隐藏"},
            {"Glass style", "ガラスのスタイル", "Style de verre", "Estilo de cristal", "玻璃样式"},
            {"Page motion", "ページの動き", "Animation des pages", "Animación de páginas", "翻页动画"},
            {"App opening effect", "アプリ起動エフェクト", "Effet d'ouverture", "Efecto al abrir apps", "应用打开效果"},
            {"Shape", "形", "Forme", "Forma", "形状"},
            {"Size", "サイズ", "Taille", "Tamaño", "大小"},
            {"Rounded", "角丸", "Arrondi", "Redondeado", "圆角"},
            {"Circle", "円", "Cercle", "Círculo", "圆形"},
            {"Square", "四角", "Carré", "Cuadrado", "方形"},
            {"Small", "小", "Petit", "Pequeño", "小"},
            {"Medium", "中", "Moyen", "Mediano", "中"},
            {"Large", "大", "Grand", "Grande", "大"},
            {"Extra large", "特大", "Très grand", "Muy grande", "特大"},
            {"Swipe down", "下にスワイプ", "Balayer vers le bas", "Deslizar hacia abajo", "下滑"},
            {"Swipe up", "上にスワイプ", "Balayer vers le haut", "Deslizar hacia arriba", "上滑"},
            {"Double tap", "ダブルタップ", "Double appui", "Doble toque", "双击"},
            {"Control centre", "コントロールセンター", "Centre de contrôle", "Centro de control", "控制中心"},
            {"Assistant", "アシスタント", "Assistant", "Asistente", "助手"},
            {"Notifications", "通知", "Notifications", "Notificaciones", "通知"},
            {"No notifications", "通知はありません", "Aucune notification", "No hay notificaciones", "没有通知"},
            {"Grid", "グリッド", "Grille", "Cuadrícula", "网格"},
            {"3 columns", "3列", "3 colonnes", "3 columnas", "3 列"},
            {"4 columns", "4列", "4 colonnes", "4 columnas", "4 列"},
            {"5 columns", "5列", "5 colonnes", "5 columnas", "5 列"},
            {"Show greeting", "あいさつを表示", "Afficher le message d'accueil", "Mostrar saludo", "显示问候语"},
            {"Show music bar", "音楽バーを表示", "Afficher la barre musicale", "Mostrar barra de música", "显示音乐栏"},
            {"Show notifications", "通知を表示", "Afficher les notifications", "Mostrar notificaciones", "显示通知"},
            {"App names", "アプリ名", "Noms des applis", "Nombres de apps", "应用名称"},
            {"Hidden apps", "非表示アプリ", "Applis masquées", "Apps ocultas", "隐藏的应用"},
            {"App lock", "アプリロック", "Verrouillage d'applis", "Bloqueo de apps", "应用锁"},
            {"Private space", "プライベートスペース", "Espace privé", "Espacio privado", "私密空间"},
            {"Private photos", "非公開の写真", "Photos privées", "Fotos privadas", "私密照片"},
            {"Focus mode", "集中モード", "Mode concentration", "Modo concentración", "专注模式"},
            {"Screen time", "スクリーンタイム", "Temps d'écran", "Tiempo de pantalla", "屏幕使用时间"},
            {"Quick note", "クイックメモ", "Note rapide", "Nota rápida", "快速便签"},
            {"Weather town", "天気の地域", "Ville pour la météo", "Ciudad del tiempo", "天气城市"},
            {"Daily Bible verse", "今日の聖書の言葉", "Verset du jour", "Versículo del día", "每日经文"},
            {"Countdown", "カウントダウン", "Compte à rebours", "Cuenta atrás", "倒计时"},
            {"Lite mode (smoother, fewer effects)", "ライトモード（軽快、効果少なめ）", "Mode léger (plus fluide)", "Modo ligero (más fluido)", "精简模式（更流畅）"},
            {"Edge glow for new notifications", "新着通知で画面の縁が光る", "Lueur des bords aux notifications", "Borde luminoso al recibir avisos", "新通知边缘发光"},
            {"Notification dots", "通知ドット", "Pastilles de notification", "Puntos de notificación", "通知圆点"},
            {"Wallpaper photo", "壁紙の写真", "Photo de fond", "Foto de fondo", "壁纸照片"},
            {"Use built-in wallpaper", "内蔵の壁紙を使う", "Utiliser le fond intégré", "Usar fondo incluido", "使用内置壁纸"},
            {"Live wallpaper (video)", "ライブ壁紙（動画）", "Fond animé (vidéo)", "Fondo animado (vídeo)", "动态壁纸（视频）"},
            {"Remove live wallpaper", "ライブ壁紙を削除", "Retirer le fond animé", "Quitar fondo animado", "移除动态壁纸"},
            {"Wallpaper sound", "壁紙の音", "Son du fond d'écran", "Sonido del fondo", "壁纸声音"},
            {"Moving wallpaper", "動く壁紙", "Fond mobile", "Fondo móvil", "视差壁纸"},
            {"Changing wallpaper (choose photos)", "壁紙の自動切替（写真を選ぶ）", "Fond changeant (choisir des photos)", "Fondo cambiante (elegir fotos)", "轮换壁纸（选择照片）"},
            {"Music widget", "音楽ウィジェット", "Widget musique", "Widget de música", "音乐小组件"},
            {"Battery widget", "バッテリーウィジェット", "Widget batterie", "Widget de batería", "电池小组件"},
            {"Photo widget (choose photo)", "写真ウィジェット（写真を選ぶ）", "Widget photo (choisir)", "Widget de foto (elegir)", "照片小组件（选择照片）"},
            {"Game Space", "ゲームスペース", "Espace jeux", "Zona de juegos", "游戏空间"},
            {"Liquid Music", "リキッドミュージック", "Liquid Musique", "Liquid Música", "液态音乐"},
            {"Screen Recorder", "画面録画", "Enregistreur d'écran", "Grabador de pantalla", "屏幕录制"},
            {"Recordings", "録画一覧", "Enregistrements", "Grabaciones", "录制文件"},
            {"Torch", "ライト", "Lampe", "Linterna", "手电筒"},
            {"Camera", "カメラ", "Appareil photo", "Cámara", "相机"},
            {"Data", "データ通信", "Données", "Datos", "移动数据"},
            {"Airplane", "機内モード", "Mode avion", "Modo avión", "飞行模式"},
            {"Do not disturb", "おやすみモード", "Ne pas déranger", "No molestar", "勿扰模式"},
            {"Record", "録画", "Enregistrer", "Grabar", "录屏"},
            {"Previous", "前へ", "Précédent", "Anterior", "上一首"},
            {"Next", "次へ", "Suivant", "Siguiente", "下一首"},
            {"Play / Pause", "再生／一時停止", "Lecture / Pause", "Reproducir / Pausa", "播放/暂停"},
            {"Timer", "タイマー", "Minuteur", "Temporizador", "计时器"},
            {"Alerts", "通知音", "Alertes", "Alertas", "提醒"},
            {"How to use", "使い方", "Mode d'emploi", "Cómo se usa", "使用方法"},
            {"What's new", "新着情報", "Nouveautés", "Novedades", "更新内容"},
            {"Developer", "開発者", "Développeur", "Desarrollador", "开发者"},
            {"Current version", "現在のバージョン", "Version actuelle", "Versión actual", "当前版本"},
            {"Check for updates", "アップデートを確認", "Rechercher des mises à jour", "Buscar actualizaciones", "检查更新"},
            {"Checking...", "確認中…", "Vérification…", "Comprobando…", "正在检查…"},
            {"Downloading the update...", "アップデートをダウンロード中…", "Téléchargement de la mise à jour…", "Descargando la actualización…", "正在下载更新…"},
            {"You have the latest version", "最新バージョンです", "Vous avez la dernière version", "Tienes la última versión", "已是最新版本"},
            {"A new version is available", "新しいバージョンがあります", "Une nouvelle version est disponible", "Hay una versión nueva", "发现新版本"},
            {"Couldn't check for updates", "アップデートを確認できませんでした", "Impossible de vérifier les mises à jour", "No se pudo buscar actualizaciones", "无法检查更新"},
            {"Report an issue", "問題を報告", "Signaler un problème", "Informar de un problema", "反馈问题"},
            {"Voice messages", "音声メッセージ", "Messages vocaux", "Mensajes de voz", "语音提示"},
            {"Play welcome message", "ようこそメッセージを再生", "Écouter le message de bienvenue", "Reproducir bienvenida", "播放欢迎语"},
            {"Back up layout and settings", "配置と設定をバックアップ", "Sauvegarder la disposition", "Copia de seguridad", "备份布局和设置"},
            {"Restore a backup", "バックアップを復元", "Restaurer une sauvegarde", "Restaurar copia", "恢复备份"},
            {"Phone setup checker", "端末の設定チェック", "Vérifier la configuration", "Revisar configuración", "手机设置检查"},
            {"Run setup again", "セットアップをやり直す", "Relancer la configuration", "Repetir configuración", "重新运行设置向导"},
            {"Reset home screen to default", "ホーム画面を初期状態に戻す", "Réinitialiser l'écran d'accueil", "Restablecer pantalla de inicio", "重置主屏幕"},
            {"Default launcher", "既定のランチャー", "Lanceur par défaut", "Launcher predeterminado", "默认启动器"},
            {"Storage access", "ストレージへのアクセス", "Accès au stockage", "Acceso al almacenamiento", "存储权限"},
            {"Notification permission", "通知の許可", "Autorisation de notification", "Permiso de notificaciones", "通知权限"},
            {"Allow access", "アクセスを許可", "Autoriser l'accès", "Permitir acceso", "允许访问"},
            {"Already allowed", "許可済み", "Déjà autorisé", "Ya permitido", "已授权"},
            {"Assistive Touch", "アシスティブタッチ", "Assistive Touch", "Toque asistido", "辅助触控"},
            {"Customise lock screen", "ロック画面をカスタマイズ", "Personnaliser le verrouillage", "Personalizar bloqueo", "自定义锁屏"},
            {"Preview lock screen", "ロック画面をプレビュー", "Aperçu du verrouillage", "Vista previa del bloqueo", "预览锁屏"},
            {"Liquid glass lock screen", "ガラスのロック画面", "Verrouillage en verre liquide", "Bloqueo de cristal líquido", "液态玻璃锁屏"},
            {"Lock wallpaper", "ロック画面の壁紙", "Fond de verrouillage", "Fondo de bloqueo", "锁屏壁纸"},
            {"Lock clock style", "ロック時計のスタイル", "Style d'horloge (verrouillage)", "Estilo del reloj de bloqueo", "锁屏时钟样式"},
            {"Lock clock colour", "ロック時計の色", "Couleur de l'horloge", "Color del reloj", "锁屏时钟颜色"},
            {"Lock clock font", "ロック時計のフォント", "Police de l'horloge", "Fuente del reloj", "锁屏时钟字体"},
            {"Lock clock size", "ロック時計の大きさ", "Taille de l'horloge", "Tamaño del reloj", "锁屏时钟大小"},
            {"Greeting words", "あいさつの言葉", "Texte d'accueil", "Texto del saludo", "问候语文字"},
            {"Checking for updates", "アップデートの確認", "Recherche de mises à jour", "Buscando actualizaciones", "检查更新中"},
            {"Download and install", "ダウンロードしてインストール", "Télécharger et installer", "Descargar e instalar", "下载并安装"},
            {"Later", "後で", "Plus tard", "Más tarde", "稍后"},
            {"Latest build", "最新ビルド", "Dernière version (build)", "Última compilación", "最新构建号"},
            {"Release date", "公開日", "Date de sortie", "Fecha de publicación", "发布日期"},
            {"Couldn't download the update", "ダウンロードできませんでした", "Échec du téléchargement", "No se pudo descargar", "下载失败"},
            {"Check your internet connection and try again.", "インターネット接続を確認して、もう一度お試しください。", "Vérifiez votre connexion et réessayez.", "Comprueba tu conexión e inténtalo de nuevo.", "请检查网络连接后重试。"},
            {"Installing... Tap Update if Android asks.", "インストール中…確認画面が出たら「更新」をタップ。", "Installation… Touchez Mettre à jour si demandé.", "Instalando… Toca Actualizar si Android lo pide.", "正在安装…如有提示请点“更新”。"}};

    private static final HashMap<String, String[]> FIND = new HashMap<>();
    private static final WeakHashMap<View, Boolean> WATCHED = new WeakHashMap<>();
    static {
        for (String[] row : WORDS) FIND.put(row[0], row);
    }

    static int chosen(Context c) {
        return c.getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("lang", 0);
    }

    /** The chosen language's locale, or null for English and Twi. */
    static Locale locale(Context c) {
        return LOCALES[chosen(c)];
    }

    static String text(Context c, String english) {
        int lang = chosen(c);
        if (lang == 1) {
            for (String[] pair : Base.TWI) if (pair[0].equals(english)) return pair[1];
        }
        String[] row = lang >= 2 ? FIND.get(english) : null;
        return row == null ? english : row[lang - 1];
    }

    /** Dates and day names follow the language too. */
    private static void useLocale(Context c) {
        Locale wanted = locale(c) == null ? PHONE : locale(c);
        if (!wanted.equals(Locale.getDefault())) Locale.setDefault(wanted);
    }

    /** Keeps a window translated as its contents change. */
    static void watch(final View root) {
        if (WATCHED.put(root, true) != null) return;
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> translate(root));
    }

    private static void translate(View view) {
        useLocale(view.getContext());
        if (chosen(view.getContext()) == 0) return;
        if (view instanceof TextView) {
            TextView t = (TextView) view;
            CharSequence hint = t.getHint();
            if (hint != null) {
                String now = hint.toString(), next = text(t.getContext(), now);
                if (!next.equals(now)) t.setHint(next);
            }
            // Never touch what somebody has typed.
            if (!(t instanceof EditText)) {
                String now = t.getText().toString(), end = "";
                if (now.endsWith("  \u203A")) {
                    end = "  \u203A";
                    now = now.substring(0, now.length() - end.length());
                }
                String next = text(t.getContext(), now);
                if (!next.equals(now)) t.setText(next + end);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) translate(group.getChildAt(i));
        }
    }

    static void start(Application app) {
        useLocale(app);
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle state) { useLocale(a); }
            @Override public void onActivityResumed(Activity a) { watch(a.getWindow().getDecorView()); }
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }
}
