package dev.musicbridge.fancymenu.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.utils.UnmodifiableConfigWrapper;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.IConfigSpec;

/**
 * Hands everything to {@link ForgeConfigSpec}, except for one case that would destroy settings.
 *
 * <p>Many editors empty a file before they write the new content. If Forge's file watcher reads it in between, Forge
 * takes the empty file for a broken one and writes the defaults over what the editor is saving. The watcher is the
 * only caller of {@link #isCorrect}, so accepting an empty file here prevents that. Forge fills in a file that is
 * empty when the game starts in {@link #acceptConfig}, which does not use this method.
 */
final class ReloadSafeSpec extends UnmodifiableConfigWrapper<ForgeConfigSpec> implements IConfigSpec<ReloadSafeSpec> {

    ReloadSafeSpec(ForgeConfigSpec spec) {
        super(spec);
    }

    @Override
    public boolean isCorrect(CommentedConfig content) {
        return content.isEmpty() || this.config.isCorrect(content);
    }

    @Override
    public void acceptConfig(CommentedConfig content) {
        this.config.acceptConfig(content);
    }

    @Override
    public boolean isCorrecting() {
        return this.config.isCorrecting();
    }

    @Override
    public int correct(CommentedConfig content) {
        return this.config.correct(content);
    }

    @Override
    public void afterReload() {
        this.config.afterReload();
    }
}
