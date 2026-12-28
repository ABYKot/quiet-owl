package app.quietstream;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Ways to help. Shows a contact address and no personal name. */
public class SupportActivity extends Activity {
    static final String MAIL = "ayk.dev.arena@gmail.com";
    static final String ARENA = "https://sudoku-arena.net/";
    /** Payment page and app download page. The rows stay hidden while these are empty. */
    static final String PAY = "", DOWNLOAD = "https://ayk-arena.github.io/quiet-owl/";

    static void mail(Activity a, String subject, String body) {
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + MAIL + "?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(body)));
        try { a.startActivity(i); }
        catch (ActivityNotFoundException e) {
            ((ClipboardManager) a.getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Email", MAIL));
            Toast.makeText(a, "No email app found. Address copied.", Toast.LENGTH_LONG).show();
        }
    }

    static void reportAd(Activity a, String site) {
        mail(a, "Ad got through" + (site.isEmpty() ? "" : " on " + site), "Site: " + site + "\nWhat the ad looked like and where it was:\n\n\nApp version " + App.VERSION + ", Android " + android.os.Build.VERSION.RELEASE);
    }

    @Override protected void onCreate(Bundle b) {
        Ui.theme(this);
        super.onCreate(b);
        Ui.bars(this, Ui.BG);
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(Ui.BG);
        s.setFitsSystemWindows(true);
        LinearLayout l = Ui.column(this);
        int p = Ui.dp(this, 20);
        l.setPadding(p, p, p, p);
        s.addView(l);
        setContentView(s);
        l.addView(Ui.weight(Ui.text(this, "Support us", 26, Ui.TEXT), 600));
        l.addView(Ui.text(this, "Quiet Owl is free. Blocking and safety features will never be locked behind a payment. These help it get better.", 15, Ui.MUTED), Ui.wide(this, 6));
        LinearLayout c = Ui.card(this);
        row(c, R.drawable.ic_flag, "Report an ad that got through", "Tell us the site and we can write a rule for it", new View.OnClickListener() { public void onClick(View v) { reportAd(SupportActivity.this, ""); } });
        row(c, R.drawable.ic_mail, "Suggest a feature or report a problem", MAIL, new View.OnClickListener() { public void onClick(View v) { mail(SupportActivity.this, "Quiet Owl feedback", "\n\nApp version " + App.VERSION + ", Android " + android.os.Build.VERSION.RELEASE); } });
        if (!DOWNLOAD.isEmpty()) row(c, R.drawable.ic_share, "Share the app", "Send friends the download page", new View.OnClickListener() { public void onClick(View v) {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Quiet Owl, a quiet browser: " + DOWNLOAD), null));
        } });
        if (!PAY.isEmpty()) row(c, R.drawable.ic_heart, "Buy us a chai", "Any amount helps", new View.OnClickListener() { public void onClick(View v) { open(PAY); } });
        l.addView(c, Ui.wide(this, 20));
        LinearLayout d = Ui.card(this), r = Ui.row(this), t = Ui.column(this);
        r.addView(Ui.siteIcon(this, "Sudoku Arena", "sudoku-arena.net", 52), Ui.lp(Ui.dp(this, 52), Ui.dp(this, 52), 0));
        t.setPadding(Ui.dp(this, 14), 0, 0, 0);
        t.addView(Ui.title(this, "Sudoku Arena"));
        t.addView(Ui.text(this, "Our own puzzle site: Sudoku, Killer, Jigsaw and more. It shows ads, which pay for extra hints and second chances.", 14, Ui.MUTED));
        r.addView(t, Ui.lp(0, -2, 1));
        d.addView(r);
        d.addView(Ui.button(this, "Play", true, new View.OnClickListener() { public void onClick(View v) { open(ARENA); } }), Ui.wide(this, 14));
        l.addView(d, Ui.wide(this, 16));
    }

    private void open(String u) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u), this, MainActivity.class)); finish(); }

    private void row(LinearLayout to, int icon, String a, String b, View.OnClickListener l) {
        LinearLayout r = Ui.row(this), t = Ui.column(this);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setBackground(Ui.press(this, 0, 12));
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(Ui.INK));
        r.addView(i, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24), 0));
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), 0, Ui.dp(this, 8));
        t.addView(Ui.text(this, a, 16, Ui.TEXT));
        t.addView(Ui.text(this, b, 13, Ui.MUTED));
        r.addView(t, Ui.lp(0, -2, 1));
        r.setOnClickListener(l);
        to.addView(r);
    }
}
