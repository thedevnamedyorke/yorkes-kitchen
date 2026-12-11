package com.yorkeskitchen;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.yorkeskitchen.core.Json;
import com.yorkeskitchen.core.RecipeWebParser;
import com.yorkeskitchen.core.SlimmingCheck;

import java.util.List;

/**
 * Browse recipe sites inside the app. When the page you're on has a recipe, a bar shows
 * its name and how Slimming World friendly it looks, with a button to add it. The recipe
 * is read from the page you're already looking at, so members-only pages work once you've
 * signed in here.
 */
public class BrowseFragment extends Fragment {
    /** Name, address. Shortcuts only: we never copy a site's recipes, you add the ones you pick. */
    private static final String[][] SITES = {
            {"Slimming World", "https://www.slimmingworld.co.uk/"},
            {"BBC Good Food (lighter)", "https://www.bbcgoodfood.com/search?q=low%20calorie%20dinner"},
    };
    /**
     * Collects what we need from the page: its hidden recipe descriptions (if any), the
     * visible text (for sites without them, like Slimming World), the title and picture.
     */
    private static final String FIND_RECIPE_JS =
            "(function(){var s=document.querySelectorAll('script[type=\"application/ld+json\"]');"
                    + "var o=[];for(var i=0;i<s.length;i++)o.push(s[i].textContent);"
                    // a quick look first: only a page with a recipe description, or both an
                    // Ingredients and a Method heading, is worth reading. A list of recipes
                    // (with "load more") isn't, and reading all of one made the phone hot.
                    + "var isRecipe=o.join(' ').indexOf('Recipe')>=0;"
                    // Otherwise: the words "Ingredients" and "Method" anywhere on the page, as
                    // labels of their own (headings, tabs, links, whatever the site uses). This
                    // walks the page's bits of text, which is cheap; reading the whole page's
                    // text on every "load more" is what made the phone hot.
                    + "if(!isRecipe){var w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,null);"
                    + "var ing=false,met=false,n,k=0;"
                    + "while((n=w.nextNode())&&k<30000&&!(ing&&met)){k++;var x=n.nodeValue;if(!x||x.length>30)continue;"
                    + "x=x.trim().toLowerCase();if(!x)continue;"
                    + "if(x==='ingredients'||x==='ingredient'||(x.indexOf('ingredients')===0&&x.length<25))ing=true;"
                    + "if(x==='method'||x==='instructions'||x==='directions'||x==='steps'||(x.indexOf('method')===0&&x.length<20))met=true;}"
                    + "isRecipe=ing&&met;}"
                    // and a single recipe's address on a recipe site (".../recipes/bean-chilli")
                    + "if(!isRecipe){var u=location.pathname.toLowerCase().replace(/\\/+$/,'');"
                    + "isRecipe=/\\/recipes?\\/[^\\/]+\\/?[^\\/]*$/.test(u)&&!/\\/(search|category|categories|collections?|all|page)\\b/.test(u)"
                    + "&&/(slimmingworld|bbcgoodfood)/.test(location.hostname);}"
                    + "if(!isRecipe&&!window.__ykForce)return 'null';"
                    + "var main=document.querySelector('main')||document.querySelector('article')||document.body;"
                    + "var img=document.querySelector('meta[property=\"og:image\"]');"
                    // the page's blocks in order, including hidden tabs (like a Method tab not open yet)
                    + "var b=[];main.querySelectorAll('h1,h2,h3,h4,h5,h6,li,p,dt,dd,td,th,button,[role=tab]').forEach(function(e){"
                    + "if(e.querySelector('li,p,h1,h2,h3,h4,h5,h6'))return;"
                    + "var t=(e.textContent||'').replace(/\\s+/g,' ').trim();if(t&&t.length<800)b.push(t);});"
                    + "var h1=document.querySelector('h1');"
                    // capped, so a very long page can't swamp the phone
                    + "var txt=main?main.innerText:'';if(txt.length>60000)txt=txt.substring(0,60000);"
                    + "var bl=b.join('\\n');if(bl.length>60000)bl=bl.substring(0,60000);"
                    + "return JSON.stringify({ld:o,text:txt,blocks:bl,"
                    + "title:h1&&h1.textContent.trim()?h1.textContent.trim():document.title,"
                    + "image:img?img.getAttribute('content'):''});})()";

    /** Clicks the page's tab with this name ("Method", "Ingredients"), if it has one. */
    private static String clickTab(String name) {
        return "(function(){var n='" + name + "'.toLowerCase();"
                + "var sets=['button,[role=tab]','a,li','span,div'];"  // real tab buttons first
                + "for(var k=0;k<sets.length;k++){var els=document.querySelectorAll(sets[k]);"
                + "for(var i=0;i<els.length;i++){var e=els[i];"
                + "if((e.textContent||'').trim().toLowerCase()===n){e.click();return true;}}}"
                + "return false;})()";
    }

    private WebView web;
    private String lastUrl = "";
    /** The page whose Method tab we've already opened, so we only do it once. */
    private String methodTabRead = "";
    private View found, loading;
    private TextView foundName, foundCheck;
    private RecipeWebParser.Imported current;
    private SlimmingCheck currentCheck;
    /** True when we only got the name and picture, and the rest needs typing in. */
    private boolean manual;
    private final Handler main = new Handler(Looper.getMainLooper());
    private OnBackPressedCallback back;

    @Nullable
    @Override
    @SuppressLint("SetJavaScriptEnabled")
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_browse, container, false);
        web = v.findViewById(R.id.web);
        found = v.findViewById(R.id.found);
        loading = v.findViewById(R.id.loading);
        foundName = v.findViewById(R.id.found_name);
        foundCheck = v.findViewById(R.id.found_check);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); // recipe sites need it, and we read the recipe with it
        s.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true); // stay signed in to member sites
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                return !"http".equals(scheme) && !"https".equals(scheme); // ignore app links etc.
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                loading.setVisibility(View.VISIBLE);
                found.setVisibility(View.GONE);
                current = null;
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                // sites like Slimming World change page without a full reload: look again
                // the back gesture goes back a page in the site whenever there's one to go to
                // (Slimming World changes page without a full load, so onPageFinished alone missed it)
                if (back != null && web != null) back.setEnabled(web.canGoBack());
                if (url == null || url.equals(lastUrl)) return;
                lastUrl = url;
                found.setVisibility(View.GONE);
                current = null;
                lookSeveralTimes();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                loading.setVisibility(View.GONE);
                back.setEnabled(web.canGoBack());
                if (url != null && url.equals(lastUrl) && current != null) return; // already read
                lastUrl = url;
                lookSeveralTimes();
            }
        });

        ChipGroup sites = v.findViewById(R.id.sites);
        for (String[] site : SITES) {
            Chip chip = Ui.chip(sites, site[0], false);
            chip.setOnClickListener(x -> web.loadUrl(site[1]));
        }
        Chip addPage = Ui.chip(sites, "➕ Add this page", false);
        addPage.setCheckable(false);
        addPage.setOnClickListener(x -> lookForRecipe(true));
        Chip other = Ui.chip(sites, "🔗 Other site…", false);
        other.setCheckable(false);
        other.setOnClickListener(x -> askForAddress());

        v.findViewById(R.id.add).setOnClickListener(x -> {
            if (current != null) WebImport.open(requireActivity(), current);
        });
        v.findViewById(R.id.found_text).setOnClickListener(x -> showSwaps());

        back = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (web != null && web.canGoBack()) {
                    web.goBack();
                } else {
                    // nothing to go back to in the site: leave the browser as usual
                    setEnabled(false);
                    requireActivity().getOnBackPressedDispatcher().onBackPressed();
                }
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), back);

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else {
            ((Chip) sites.getChildAt(0)).setChecked(true);
            web.loadUrl(SITES[0][1]);
        }
        return v;
    }

    /**
     * Slimming World draws the recipe a few seconds after the page has loaded (longer on a
     * slow connection), so one look isn't enough: look a few times over about ten seconds,
     * stopping as soon as it's found. Each look starts with a cheap check, so a page with
     * no recipe costs next to nothing; only a recipe page is read in full, once.
     */
    private void lookSeveralTimes() {
        main.removeCallbacksAndMessages(null);
        for (int delay : new int[]{800, 2000, 4000, 7000, 11000}) {
            main.postDelayed(() -> lookForRecipe(false), delay);
        }
    }

    /**
     * Reads the recipe on the page and shows the Add bar. With {@code add} (the
     * "Add this page" button) it goes straight to adding it, even if it could only
     * get the name.
     */
    private void lookForRecipe(boolean add) {
        if (web == null || !isAdded()) return;
        if (!add && current != null && !manual) return; // already found (its method is read from the tab separately)
        // one look at a time, but never stuck: a look that hasn't come back in 5 seconds
        // (say the page was left halfway) doesn't block the next one
        if (busy && !add && System.currentTimeMillis() - busySince < 5000) return;
        busy = true;
        busySince = System.currentTimeMillis();
        String url = web.getUrl();
        // "Add this page" reads it even if it doesn't look like a recipe
        web.evaluateJavascript("window.__ykForce=" + add + ";", null);
        web.evaluateJavascript(FIND_RECIPE_JS, result -> {
            if (!isAdded() || result == null || result.equals("null") || result.equals("\"null\"")) {
                busy = false;
                if (add && isAdded()) Ui.toast(requireContext(), "Couldn't read this page");
                return;
            }
            com.yorkeskitchen.core.Settings settings = Store.get(requireContext()).settings;
            List<String> staples = new java.util.ArrayList<>(settings.staples);
            // reading the page's text is the slow part: done off the screen's thread
            RecipeWebParser.Imported[] out = new RecipeWebParser.Imported[1];
            boolean[] wasManual = new boolean[1];
            Background.quick(() -> {
                try {
                    out[0] = read(result, url, settings, add, wasManual);
                } catch (RuntimeException e) {
                    out[0] = null;
                }
            }, () -> {
                busy = false;
                if (!isAdded() || web == null) return;
                if (out[0] == null) {
                    if (add) Ui.toast(requireContext(), "Couldn't read this page");
                    return;
                }
                show(out[0], url, add, wasManual[0], staples);
            });
        });
    }

    /** True while a page is being read, so looks don't pile up. */
    private boolean busy;
    private long busySince;

    /** Turns what the page gave us into a recipe, or null. Runs in the background. */
    private static RecipeWebParser.Imported read(String result, String url, com.yorkeskitchen.core.Settings settings,
                                                 boolean add, boolean[] manualOut) {
        // the result is a JSON string holding our JSON object
        java.util.Map<String, Object> page = Json.obj(Json.parse((String) Json.parse(result)));
        StringBuilder html = new StringBuilder();
        for (Object script : Json.arr(page.get("ld"))) {
            html.append("<script type=\"application/ld+json\">").append(script).append("</script>");
        }
        RecipeWebParser.Imported im = RecipeWebParser.fromHtml(html.toString(), url, settings);
        manualOut[0] = false;
        if (im == null || im.recipe.ingredients.isEmpty()) {
            // no hidden description: read the "Ingredients" and "Method" sections on the page,
            // first as shown, then including hidden tabs
            String title = Json.str(page, "title", "");
            com.yorkeskitchen.core.Recipe r = com.yorkeskitchen.core.RecipeTextParser.fromPageText(
                    Json.str(page, "text", ""), title, settings);
            if (r == null) {
                r = com.yorkeskitchen.core.RecipeTextParser.fromPageText(Json.str(page, "blocks", ""), title, settings);
            }
            if (r == null) {
                // a recipe page we can't read well: still offer to add it, to fill in by hand
                if (!add && !Json.str(page, "text", "").toLowerCase(java.util.Locale.ROOT).contains("ingredient")) return null;
                r = new com.yorkeskitchen.core.Recipe();
                r.name = title.split("\\s+[|–—-]\\s+")[0].trim();
                manualOut[0] = true;
            }
            r.sourceUrl = url == null ? "" : url;
            im = new RecipeWebParser.Imported();
            im.recipe = r;
            im.imageUrl = Json.str(page, "image", "");
        }
        return im;
    }

    /** Shows the Add bar for what was read (back on the screen's thread). */
    private void show(RecipeWebParser.Imported im, String url, boolean add, boolean wasManual, List<String> staples) {
        manual = wasManual;
        current = im;
        if (!manual && im.recipe.method.isEmpty() && url != null && !url.equals(methodTabRead)) {
            methodTabRead = url;
            readMethodTab(im);
        }
        if (add) {
            WebImport.open(requireActivity(), im);
            return;
        }
        currentCheck = SlimmingCheck.of(im.recipe, staples);
        foundName.setText(im.recipe.name);
        foundCheck.setText(manual ? "Couldn't read it all: add it and fill in the rest"
                : currentCheck.headline() + (currentCheck.swaps.isEmpty() ? "" : " · tap to see"));
        found.setVisibility(View.VISIBLE);
    }

    /**
     * The method is often in a tab that isn't open. Opens it, reads the steps, then puts
     * the Ingredients tab back the way it was.
     */
    private void readMethodTab(RecipeWebParser.Imported im) {
        web.evaluateJavascript(clickTab("Method"), clicked -> {
            if (!"true".equals(clicked)) return;
            main.postDelayed(() -> {
                if (web == null || !isAdded()) return;
                web.evaluateJavascript("window.__ykForce=true;", null);
                web.evaluateJavascript(FIND_RECIPE_JS, result -> {
                    if (web != null) web.evaluateJavascript(clickTab("Ingredients"), null);
                    if (result == null || !isAdded()) return;
                    com.yorkeskitchen.core.Settings settings = Store.get(requireContext()).settings;
                    List<String> steps = new java.util.ArrayList<>();
                    Background.quick(() -> {
                        try {
                            java.util.Map<String, Object> page = Json.obj(Json.parse((String) Json.parse(result)));
                            steps.addAll(com.yorkeskitchen.core.RecipeTextParser.methodFromPageText(
                                    Json.str(page, "text", ""), settings));
                        } catch (RuntimeException ignored) {
                            // keep what we have: the steps can be typed in
                        }
                    }, () -> {
                        if (current == im && im.recipe.method.isEmpty()) im.recipe.method.addAll(steps);
                    });
                });
            }, 700);
        });
    }

    private void showSwaps() {
        if (currentCheck == null || current == null || manual) return;
        StringBuilder msg = new StringBuilder();
        if (currentCheck.notFree.isEmpty()) {
            msg.append("Every ingredient is Free, Speed or a Healthy Extra (by our rough guide).");
        } else {
            msg.append("Swaps to make it Slimming World friendly:\n");
            for (String swap : currentCheck.swaps) msg.append("\n•  ").append(swap);
            for (String n : currentCheck.notFree) {
                boolean covered = false;
                for (String swap : currentCheck.swaps) if (swap.startsWith(n + " →")) covered = true;
                if (!covered) msg.append("\n•  ").append(n).append(": no easy swap");
            }
        }
        Sheet.of(requireContext(), current.recipe.name, msg.toString())
                .button("➕ Add this recipe", () -> WebImport.open(requireActivity(), current))
                .show();
    }

    private void askForAddress() {
        LinearLayout form = Ui.form(requireContext());
        EditText url = Ui.field(form, "Web address", "", InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Open a site")
                .setView(form)
                .setPositiveButton("Open", (d, w) -> {
                    String u = Ui.text(url);
                    if (!u.startsWith("http")) u = "https://" + u;
                    web.loadUrl(u);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * A web page keeps running its scripts and animations even when you can't see it (on
     * the add-recipe screen, say), which warms the phone and drains the battery. So the
     * page is paused whenever this screen isn't showing.
     */
    @Override
    public void onPause() {
        super.onPause();
        main.removeCallbacksAndMessages(null);
        if (web != null) {
            web.onPause();
            web.pauseTimers();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (web != null) {
            web.resumeTimers();
            web.onResume();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override
    public void onDestroyView() {
        main.removeCallbacksAndMessages(null);
        if (web != null) {
            // a WebView must be taken off the screen and emptied before it's destroyed, or it
            // can hold on to the whole page (and this screen) after it's closed
            web.stopLoading();
            web.setWebViewClient(new WebViewClient());
            if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
            web.removeAllViews();
            web.destroy();
        }
        web = null;
        super.onDestroyView();
    }
}
