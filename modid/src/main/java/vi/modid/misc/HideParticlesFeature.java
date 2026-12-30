package vi.modid.misc;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import vi.modid.client.BlazeParticlesClient;
import vi.modid.core.Category;
import vi.modid.core.Feature;
import vi.modid.core.Setting;
import vi.modid.render.HiddenParticles;

import java.util.Set;

/**
 * Hides particles that only get in the way. SkyBlock uses particles as signs too (burrows, the Wishing Compass, powder
 * chests, boss warnings), and those are always sent by the server. So apart from explosions, damage hearts and sword
 * sweeps, this only hides particles the game makes by itself.
 */
public class HideParticlesFeature extends Feature {
    private static final Set<ParticleType<?>> EXPLOSIONS = Set.of(ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER);
    private static final Set<ParticleType<?>> HEARTS = Set.of(ParticleTypes.DAMAGE_INDICATOR, ParticleTypes.SWEEP_ATTACK);
    private static final Set<ParticleType<?>> SPARKS = Set.of(ParticleTypes.CRIT, ParticleTypes.ENCHANTED_HIT);
    private static final Set<ParticleType<?>> SWIRLS = Set.of(ParticleTypes.ENTITY_EFFECT, ParticleTypes.EFFECT,
            ParticleTypes.INSTANT_EFFECT);
    private static final Set<ParticleType<?>> AIR = Set.of(ParticleTypes.ASH, ParticleTypes.WHITE_ASH,
            ParticleTypes.CRIMSON_SPORE, ParticleTypes.WARPED_SPORE, ParticleTypes.SPORE_BLOSSOM_AIR,
            ParticleTypes.FALLING_SPORE_BLOSSOM, ParticleTypes.MYCELIUM, ParticleTypes.CHERRY_LEAVES,
            ParticleTypes.PALE_OAK_LEAVES, ParticleTypes.TINTED_LEAVES, ParticleTypes.RAIN);
    private static final Set<ParticleType<?>> FIRE = Set.of(ParticleTypes.SMOKE, ParticleTypes.LARGE_SMOKE,
            ParticleTypes.WHITE_SMOKE, ParticleTypes.CAMPFIRE_COSY_SMOKE, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
            ParticleTypes.FLAME, ParticleTypes.SMALL_FLAME, ParticleTypes.SOUL_FIRE_FLAME,
            ParticleTypes.COPPER_FIRE_FLAME, ParticleTypes.LAVA);

    public final Setting.Bool explosions = add(new Setting.Bool("explosions", "Explosions", true));
    public final Setting.Bool hearts = add(new Setting.Bool("hearts", "Damage Hearts And Sword Sweeps", true));
    public final Setting.Bool sparks = add(new Setting.Bool("sparks", "Hit Sparks And Arrow Trails", true));
    public final Setting.Bool deaths = add(new Setting.Bool("deaths", "Mob Death Clouds", true));
    public final Setting.Bool swirls = add(new Setting.Bool("swirls", "Potion Swirls", true));
    public final Setting.Bool blocks = add(new Setting.Bool("blocks", "Block Breaking Bits", true));
    public final Setting.Bool fireworks = add(new Setting.Bool("fireworks", "Fireworks", true));
    public final Setting.Bool air = add(new Setting.Bool("air", "Falling Leaves, Ash And Rain Splashes", true));
    public final Setting.Bool blazes = add(new Setting.Bool("blazes", "Smoke And Flames Around Blazes (And Blaze Slayer)", true));
    public final Setting.Bool fire = add(new Setting.Bool("fire", "Smoke And Flames From Blocks And Mobs", false));
    public final Setting.Bool blazeDebug = add(new Setting.Bool("blaze_debug", "Log Particles Hypixel Sends Near Blazes (debug)", false));

    public HideParticlesFeature() {
        super("hide_particles", "Hide Particles",
                "Hides particles that get in the way. Turn on the kinds you want gone. Particles SkyBlock uses to show you "
                        + "something, like burrows and boss warnings, stay.",
                Category.MISC);
        setEnabled(true);
        HiddenParticles.register((particle, x, y, z) -> isEnabled() && hides(particle.getType(), x, y, z));
    }

    private boolean hides(ParticleType<?> type, double x, double y, double z) {
        if (HiddenParticles.fromServer() && blazeDebug.get()) BlazeParticlesClient.count(type, x, y, z);
        if (EXPLOSIONS.contains(type)) return explosions.get();
        if (HEARTS.contains(type)) return hearts.get();
        if (HiddenParticles.fromServer()) return false;
        if (type == ParticleTypes.POOF) return deaths.get();
        if (type == ParticleTypes.FLASH) return fireworks.get();
        // never add FIREWORK here: the game crashes when that one is missing. FireworkSparksMixin leaves them out
        return sparks.get() && SPARKS.contains(type) || swirls.get() && SWIRLS.contains(type)
                || air.get() && AIR.contains(type) || FIRE.contains(type)
                && (fire.get() || blazes.get() && BlazeParticlesClient.near(x, y, z));
    }

    /** For the few particles that don't pass through {@link HiddenParticles#hides}: is this kind hidden now? */
    public boolean hidesNow(Setting.Bool kind) {
        return isEnabled() && kind.get() && !HiddenParticles.showAll();
    }
}
