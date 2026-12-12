# Keep Custom Views used in XML layouts
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Keep Custom View classes in app ui package
-keep class org.mhs.deenlypro.ui.** { *; }

# Keep Data Models
-keep class org.mhs.deenlypro.data.** { *; }
