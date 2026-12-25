package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import java.util.ArrayList;
import java.util.List;

/** The two weapon slots: magazines, reloading and the pace of fire. What a shot does is in {@link Firing}. */
final class Arsenal {
    private static final class Slot {
        final WeaponDef def;
        int ammo;
        /** Seconds the running reload takes in all and has left; both 0 when none runs. */
        float reload;
        float reloadLeft;
        float cooldown;

        Slot(WeaponDef def) {
            this.def = def;
        }
    }

    private final RunContext ctx;
    private final Firing firing;
    private final Slot[] slots = new Slot[2];
    private int hand;

    Arsenal(RunContext ctx, Firing firing) {
        this.ctx = ctx;
        this.firing = firing;
    }

    /** Putting the same weapon back keeps its magazine; anything else arrives loaded. */
    void equip(int place, String id) {
        if (id == null) {
            slots[place] = null;
        } else if (slots[place] == null || !slots[place].def.id().equals(id)) {
            slots[place] = new Slot(Weapons.ALL.get(id));
            slots[place].ammo = magazine(slots[place].def);
        }
        if (slots[hand] == null && slots[1 - hand] != null) {
            hand = 1 - hand;
        }
    }

    void select(int place) {
        if (place >= 0 && place < slots.length && slots[place] != null) {
            hand = place;
        }
    }

    int hand() {
        return hand;
    }

    private int magazine(WeaponDef def) {
        return Math.max(1, Math.round(def.magazine() * ctx.stats().get(Stat.MAGAZINE)));
    }

    /** @param free false while the hands are busy with the drill */
    void tick(PlayerInput in, Aim aim, boolean free, float fury, float dt) {
        for (Slot s : slots) {
            if (s != null) {
                pass(s, dt);
            }
        }
        Slot s = slots[hand];
        if (s == null) {
            return;
        }
        if (in.is(PlayerInput.RELOAD) && s.ammo < magazine(s.def)) {
            reload(s, aim);
        }
        // A hair of tolerance, or rounding would cost every shot a tick.
        if (in.is(PlayerInput.FIRE) && free && s.reload == 0 && s.cooldown <= 1e-4f) {
            s.cooldown += 1 / (s.def.rate() * ctx.stats().get(Stat.FIRE_RATE));
            s.ammo--;
            firing.shoot(s.def, aim, fury);
            if (s.ammo <= 0) {
                reload(s, aim);
            }
        }
    }

    /** Both weapons reload, the one on the back too. */
    private void pass(Slot s, float dt) {
        // The rest of a tick carries over while firing goes on, so the average rate is exact.
        s.cooldown = Math.max(-dt, s.cooldown - dt);
        if (s.reload > 0) {
            s.reloadLeft -= dt;
            if (s.reloadLeft <= 0) {
                s.reload = 0;
                s.reloadLeft = 0;
                s.ammo = magazine(s.def);
                ctx.events().cue("sfx.reload_end", ctx.player().body().centerX(), ctx.player().body().centerY());
            }
        }
    }

    private void reload(Slot s, Aim aim) {
        if (s.reload == 0) {
            s.reload = Math.max(RunContext.DT, s.def.reload() * ctx.stats().get(Stat.RELOAD_TIME));
            s.reloadLeft = s.reload;
            ctx.events().cue("sfx.reload_start", aim.x(), aim.y());
        }
    }

    List<PlayerView.WeaponView> views() {
        List<PlayerView.WeaponView> views = new ArrayList<>();
        for (Slot s : slots) {
            if (s == null) {
                views.add(null);
                continue;
            }
            float reload01 = s.reload == 0 ? 0 : Math.clamp(1 - s.reloadLeft / s.reload, 0.01f, 1);
            views.add(new PlayerView.WeaponView(s.def.id(), Math.max(0, s.ammo), magazine(s.def), reload01));
        }
        return views;
    }
}
