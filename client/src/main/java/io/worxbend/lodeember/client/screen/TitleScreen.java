package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.client.render.GameRenderer;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.ContractBoard;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStore;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.run.RunSetup;
import java.util.List;

/** Name, menu and a living cave. */
public final class TitleScreen extends UiScreen {
    private final Expedition cave;
    private final GameRenderer renderer;
    private final Logo logo = new Logo();
    private final String warning;
    private final Profile profile;
    private final List<FeatView> feats;
    private TextureRegion picture;
    private int row;

    public TitleScreen(Services services) {
        super(services);
        Profile nobody = Profile.fresh(1);
        cave = Expedition.start(new RunSetup(RunSpec.first(1), nobody, SaveStores.memory(nobody), new TitleCave()), _ -> { });
        cave.player().teleport(TitleCave.X, TitleCave.FLOOR);
        renderer = GameRenderer.create(services.sprites(), services.settings());
        services.saves().retry();
        warning = warning(services.saves());
        profile = services.saves().load().profile();
        feats = Feats.all(profile);
        // Let the falls reach the ground before anyone looks.
        for (int i = 0; i < 90; i++) {
            step(TitleCave.X + 90, TitleCave.FLOOR - 40);
        }
        services.audio().seed(1);
        services.audio().music("mus.title", 1);
        services.audio().ambience("biome.rootloam");
    }

    /** What the game opens with: a new player goes straight into the first expedition, after one question. */
    public static Screen first(Services services) {
        SaveStore.Loaded saved = services.saves().load();
        if (!services.settings().asked) {
            return new FirstStartScreen(services);
        }
        boolean fresh = saved.source() == SaveStore.Source.NEW && saved.profile().runs() == 0;
        return fresh ? play(services) : new TitleScreen(services);
    }

    /** The board, or on the first run its only contract at once. */
    static Screen play(Services services) {
        Profile profile = services.saves().load().profile();
        List<RunSpec> offers = ContractBoard.offers(profile, 0);
        return offers.size() == 1 && offers.getFirst().firstRun() ? new LoadingScreen(services, offers.getFirst(), profile)
                : new ContractsScreen(services, profile);
    }

    /** What the player has to know about the save before anything else, or null. */
    static String warning(SaveStore saves) {
        SaveStore.Source source = saves.load().source();
        if (source != SaveStore.Source.TOO_NEW && saves.locked()) {
            return "Another copy of the game is open. Nothing will be saved here";
        }
        if (saves.unsaved()) {
            return "Not saved yet. The game will try again";
        }
        return switch (source) {
            case BACKUP -> "The save was damaged. The backup from before the last change was loaded";
            case NEW_AFTER_DAMAGE -> "The save was damaged and set aside. This is a new start";
            case TOO_NEW -> "This save comes from a newer version of the game. Nothing will be saved";
            case MAIN, NEW -> null;
        };
    }

    @Override
    void layout(int w, int h) {
        int x = w * 40 / Canvas.W;
        // With large text the rows begin right below the name and stand closer.
        boolean compact = w < 400;
        int y = compact ? Math.round(h * 0.2f) + 52 : Math.round(h * 0.52f);
        row = compact ? 14 : 16;
        item(x, y, 0, "Play", () -> services.screens().show(play(services)));
        item(x, y, 1, "Upgrades and records", () -> services.screens().push(new RecordsScreen(services, profile)));
        item(x, y, 2, FeatsScreen.title(feats), () -> services.screens().push(new FeatsScreen(services, feats)));
        item(x, y, 3, "How to play", () -> services.screens().push(new HandbookScreen(services, true)));
        item(x, y, 4, "Settings", () -> services.screens().push(new SettingsScreen(services)));
        item(x, y, 5, "Quit", () -> Gdx.app.exit());
    }

    private void item(int x, int y, int place, String text, Runnable action) {
        buttons.text(text, text, x, y + place * row, action);
    }

    @Override
    void back() {
        buttons.focus("Quit");
    }

    @Override
    public void tick(InputState in) {
        float zoom = services.canvas().zoom();
        step(renderer.worldX(in.mouseX() / zoom), renderer.worldY(in.mouseY() / zoom));
        super.tick(in);
    }

    private void step(float aimX, float aimY) {
        TitleCave.flow(cave);
        cave.tick(new PlayerInput(0, aimX, aimY));
        cave.drain(renderer::event);
        renderer.tick(cave);
    }

    @Override
    public void prepare() {
        picture = renderer.draw(cave);
    }

    @Override
    void backdrop(Canvas c) {
        c.world(picture, 0xffffff);
        // Darker towards the menu, so that it reads whatever flows by.
        for (int i = 0; i < 8; i++) {
            c.fill(0, 0, (c.w() / 3f) * (8 - i) / 8f, c.h() + 1, Palette.INK[0], 0.09f);
        }
    }

    @Override
    void paint(Canvas c) {
        logo.draw(c, (c.w() - logo.width()) / 2f, Math.round(c.h() * 0.2f), services.settings().reduceMotion ? 0 : cave.tick());
        c.labelCentered("Dig, haul, and get out before the Deep wakes", c.w() / 2f, Math.round(c.h() * 0.2f) + 36, Palette.BONE[4], 1);
        if (warning != null) {
            List<String> lines = PixelFont.wrap(warning, c.w() - 40);
            for (int i = 0; i < lines.size(); i++) {
                c.labelCentered(lines.get(i), c.w() / 2f, c.h() - 12 - (lines.size() - 1 - i) * PixelFont.LINE, Palette.FLESH[5], 1);
            }
        }
    }

    @Override
    public void dispose() {
        renderer.dispose();
        logo.dispose();
        cave.close();
    }
}
