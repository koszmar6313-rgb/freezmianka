package pl.automod;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public class AutoLosowanie implements ClientModInitializer {
    private static final int CEL = 50;        // zatrzymaj od tylu procent
    private static final int PRZERWA = 5;     // ticki miedzy wynikiem a kliknieciem (20 = 1 s)
    private static final int LIMIT = 60;      // ile tickow czekac na wynik

    private static final Pattern WYNIK = Pattern.compile("Wylosowano:\\s*\\+?(\\d+)%");

    private boolean dziala, czekaNaWynik;
    private int przerwa, czekanie, bezGui;
    private ButtonWidget przycisk;

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof GenericContainerScreen)) return;
            przycisk = ButtonWidget.builder(napis(), b -> {
                if (dziala) stop(client, "Zatrzymano.");
                else start();
            }).dimensions(5, 5, 110, 20).build();
            Screens.getButtons(screen).add(przycisk);
        });

        // tylko wiadomosci serwera, nie czat graczy
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!dziala || !czekaNaWynik) return;
            Matcher m = WYNIK.matcher(Formatting.strip(message.getString()));
            if (!m.find()) return;
            czekaNaWynik = false;
            przerwa = PRZERWA;
            if (Integer.parseInt(m.group(1)) >= CEL) {
                stop(MinecraftClient.getInstance(), "Wylosowano +" + m.group(1) + "%!");
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        if (!dziala) return;
        if (client.player == null || client.interactionManager == null) {
            stop(client, "Rozlaczono.");
            return;
        }
        if (!(client.currentScreen instanceof GenericContainerScreen gui)) {
            if (++bezGui > 20) stop(client, "GUI zamkniete, zatrzymano.");
            return;
        }
        bezGui = 0;
        if (czekaNaWynik) {
            // bez ponownego klikania, zeby nie nadpisac dobrego wyniku
            if (++czekanie > LIMIT) stop(client, "Brak wyniku na czacie, zatrzymano.");
            return;
        }
        if (przerwa > 0) {
            przerwa--;
            return;
        }
        for (Slot slot : gui.getScreenHandler().slots) {
            if (slot.inventory == client.player.getInventory()) continue;
            if (!slot.getStack().isOf(Items.WARD_ARMOR_TRIM_SMITHING_TEMPLATE)) continue;
            czekaNaWynik = true;
            czekanie = 0;
            client.interactionManager.clickSlot(gui.getScreenHandler().syncId, slot.id, 0,
                    SlotActionType.PICKUP, client.player);
            return;
        }
        if (++czekanie > LIMIT) stop(client, "Nie widze przycisku losowania.");
    }

    private void start() {
        dziala = true;
        czekaNaWynik = false;
        przerwa = czekanie = bezGui = 0;
        przycisk.setMessage(napis());
    }

    private void stop(MinecraftClient client, String powod) {
        dziala = false;
        if (przycisk != null) przycisk.setMessage(napis());
        if (client.player != null) client.player.sendMessage(Text.literal("[Auto] " + powod), false);
    }

    private Text napis() {
        return Text.literal(dziala ? "STOP" : "AUTO LOSUJ");
    }
}
