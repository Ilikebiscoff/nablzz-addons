package com.nablzz.addons.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.nablzz.addons.Feature;
import com.nablzz.addons.Features;
import com.nablzz.addons.NablzzScreen;
import com.nablzz.addons.NablzzScreen.Control;
import com.nablzz.addons.Prefs;
import com.nablzz.addons.Report;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Clicks every button, switch, slider, choice and text box of the menu with the real mouse and looks at what changed. */
final class ClickTest {
    private final ClientGameTestContext c;
    private final BiConsumer<Boolean, String> check;
    /** This part of how many does every n-th control. */
    private final int part, parts;
    private int fine;

    ClickTest(ClientGameTestContext c, BiConsumer<Boolean, String> check, int part, int parts) {
        this.part = part;
        this.parts = parts;
        this.c = c;
        this.check = check;
    }

    void run() {
        c.runOnClient(mc -> {
            mc.options.guiScale().set(3); // smaller pages than in the photos: most controls have to be scrolled to
            mc.resizeGui();
        });
        if (part == 0) home();
        if (part == parts - 1) pagesAndTabs();
        fresh();
        c.getInput().pressKey(InputConstants.KEY_ESCAPE);
        c.waitTicks(3);
        check.accept(c.computeOnClient(mc -> mc.gui.screen() == null), "Escape closes the menu");
        fresh();
        List<Control> every = get(NablzzScreen::controls);
        List<Control> all = java.util.stream.IntStream.range(0, every.size()).filter(i -> i % parts == part).mapToObj(every::get).toList();
        for (Control k : all) {
            try {
                control(k);
            } catch (RuntimeException e) {
                check.accept(false, k.name() + " (" + k.kind() + "): " + e);
                for (Throwable t = e.getCause(); t != null; t = t.getCause()) System.out.println("[NABLZZ]   because of " + t);
            }
        }
        check.accept(fine == all.size(), fine + " of " + all.size() + " controls do what they should");
        String report = c.computeOnClient(Report::build);
        check.accept(!report.contains("a button failed"), "no button failed");
        for (String line : report.split("\n")) if (line.contains("a button failed")) System.out.println("[NABLZZ] " + line);
    }

    // ---- start page, sidebar and tabs ---------------------------------------------------------------------------

    private void home() {
        fresh();
        boolean before = c.computeOnClient(mc -> Prefs.byCategory);
        click(get(s -> s.homeSpots().get(before ? 0 : 1)));
        check.accept(c.computeOnClient(mc -> Prefs.byCategory) != before, "the start page switches between islands and categories");
        click(get(s -> s.homeSpots().get(before ? 1 : 0)));
        click(get(s -> s.homeSpots().get(1))); // categories: no group is "here" and opens by itself
        int folded = c.computeOnClient(mc -> Prefs.COLLAPSED.size());
        click(get(s -> s.homeSpots().get(2)));
        check.accept(c.computeOnClient(mc -> Prefs.COLLAPSED.size()) != folded, "a group on the start page folds up");
        click(get(s -> s.homeSpots().get(2)));
        for (Feature f : List.copyOf(Features.all())) {
            fresh();
            click(get(NablzzScreen::searchSpot));
            c.getInput().typeChars(f.description().isEmpty() ? f.name() : f.description());
            c.waitTicks(3);
            // the play button comes before its card, so the last spot of the first card opens the page
            click(get(s -> s.homeSpots().get(f.hasRunButton() ? 1 : 0)));
            check.accept(f.id().equals(get(NablzzScreen::currentModule)), "search and the card of " + f.name());
        }
    }

    private void pagesAndTabs() {
        fresh();
        for (int i = 0; i < get(NablzzScreen::pages); i++) {
            int page = i;
            c.runOnClient(mc -> screen().mouseScrolled(0, 200, 0, page < 3 ? 100 : -1)); // bring it into view
            c.waitTicks(2);
            click(get(s -> s.pageSpot(page)));
            check.accept(get(NablzzScreen::page) == page, "page " + page + " in the list on the left");
            if (page == 0 || get(NablzzScreen::page) != page) continue;
            for (int t = 0; t < get(NablzzScreen::tabs); t++) {
                int tab = t;
                click(get(s -> s.tabSpot(tab)));
                if (get(NablzzScreen::tab) != tab) check.accept(false, "tab " + tab + " of " + get(NablzzScreen::currentModule));
            }
        }
    }

    // ---- controls -----------------------------------------------------------------------------------------------

    private void control(Control k) {
        fresh();
        show(k);
        String before = value(k), wrong = null;
        switch (k.kind()) {
            case "Toggle" -> {
                click(k, 0);
                String on = value(k);
                click(k, 0);
                if (on.equals(before)) wrong = "stays " + before;
                else if (!value(k).equals(before)) wrong = "does not go back";
            }
            case "Slider" -> {
                for (double f : new double[]{0.2, 0.8}) {
                    click(k, f);
                    double v = Double.parseDouble(value(k));
                    if (Math.abs(v - f) > 0.26) wrong = "a click at " + f + " gives " + v;
                }
            }
            case "Choice" -> {
                int n = Integer.parseInt(before.split("/")[1]), at = Integer.parseInt(before.split("/")[0]);
                for (int i = 1; i <= n && wrong == null; i++) {
                    click(k, 1);
                    if (!value(k).equals((at + i) % n + "/" + n)) wrong = "option " + (at + i) % n + " shows " + value(k);
                }
                click(k, 0);
                if (wrong == null && n > 1 && !value(k).equals((at + n - 1) % n + "/" + n)) wrong = "does not go back";
            }
            case "Text", "Numbers" -> {
                for (double f : k.kind().equals("Text") ? new double[]{0} : new double[]{0, 1}) {
                    click(k, f);
                    c.getInput().pressKey(InputConstants.KEY_END);
                    c.runOnClient(mc -> { // a click puts the cursor somewhere: empty the box first
                        for (int i = 0; i < 90; i++) screen().keyPressed(new net.minecraft.client.input.KeyEvent(InputConstants.KEY_BACKSPACE, 0, 0));
                    });
                    c.getInput().typeChars(f == 0 ? "37" : "45");
                    c.waitTicks(2);
                }
                boolean one = k.kind().equals("Text") || get(s -> s.spot(k, 0)[0] == s.spot(k, 1)[0]);
                if (!value(k).contains("37") && !(one && value(k).contains("45"))) wrong = "typed 37, it has \"" + value(k) + "\"";
                if (k.kind().equals("Numbers") && value(k).contains(" ") && !value(k).endsWith("45") && !value(k).equals("45 45"))
                    wrong = "typed 45, it has \"" + value(k) + "\"";
            }
            case "Add" -> {
                click(k, 0);
                c.getInput().typeChars("Somebody12");
                c.waitTicks(2);
                if (!value(k).equals("Somebody12")) wrong = "typed a name, it has \"" + value(k) + "\"";
                click(k, 1);
                if (message().isEmpty()) wrong = "says nothing";
            }
            case "ConfirmButton" -> {
                click(k, 0);
                if (!value(k).equals("Click again")) wrong = "does not ask again";
                click(k, 0);
                if (wrong == null) wrong = answered();
            }
            case "Button", "Hero" -> {
                click(k, 0);
                wrong = answered();
                c.waitTicks(5);
                if (wrong != null && c.computeOnClient(mc -> screen() == null || screen().page() != k.module())) wrong = null; // it opened another page
                if (k.kind().equals("Hero")) System.out.println("[NABLZZ] start " + k.name() + ": " + c.computeOnClient(mc -> Features.running() != null ? "runs" : message()));
            }
            default -> wrong = "unknown kind";
        }
        c.runOnClient(Features::stopAll);
        if (wrong == null) fine++;
        else check.accept(false, k.name() + " (" + k.kind() + "): " + wrong);
    }

    /** Null when the press closed the menu, opened something else or said something that is not a failure. */
    private String answered() {
        String m = message();
        if (m == null) return null;
        System.out.println("[NABLZZ]   says: " + m);
        return m.isEmpty() ? "nothing happens" : m.startsWith("That did not work") ? m : null;
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    private static NablzzScreen screen() {
        return net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof NablzzScreen s ? s : null;
    }

    private <T> T get(Function<NablzzScreen, T> f) {
        return c.computeOnClient(mc -> f.apply(screen()));
    }

    private String value(Control k) {
        return get(s -> s.value(k));
    }

    /** What the bar at the bottom says, or null when the menu is not open any more. */
    private String message() {
        return c.computeOnClient(mc -> screen() == null ? null : screen().message());
    }

    private void fresh() {
        c.setScreen(() -> new NablzzScreen("home"));
        c.waitTicks(5); // it fades in and moves up while it opens
    }

    private void show(Control k) {
        c.runOnClient(mc -> screen().show(k));
        c.waitTicks(3);
    }

    private void click(Control k, double f) {
        click(get(s -> s.spot(k, f)));
    }

    private void click(int[] at) {
        double scale = c.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        c.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        c.waitTicks(1);
        c.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        c.waitTicks(2);
    }
}
