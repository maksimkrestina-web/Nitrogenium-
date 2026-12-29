package dev.nitrogenium.start;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.util.filefix.FileFixException;
import net.minecraft.util.filefix.FileFixerUpper;
import net.minecraft.util.worldupdate.UpgradeProgress;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

/** Moves the files of worlds of older versions to where this version looks for them; set up when there is such a world, like {@link LazyFixer}. */
public final class LazyFileFixer extends FileFixerUpper {
	private final Supplier<FileFixerUpper> make;
	private volatile FileFixerUpper real;

	public LazyFileFixer(Supplier<FileFixerUpper> make) {
		super(null, List.of(), 0);
		this.make = make;
	}

	private FileFixerUpper real() {
		FileFixerUpper r = real;
		if (r != null) return r;
		synchronized (this) {
			if (real == null) real = make.get();
			return real;
		}
	}

	@Override
	public boolean requiresFileFixing(int version) {
		return version < SharedConstants.getCurrentVersion().dataVersion().version() && real().requiresFileFixing(version);
	}

	@Override
	public Dynamic<?> fix(LevelStorageSource.LevelStorageAccess world, Dynamic<?> data, UpgradeProgress progress) throws FileFixException {
		return real().fix(world, data, progress);
	}

	@Override
	public Dynamic<?> fix(LevelStorageSource.LevelStorageAccess world, Dynamic<?> data, UpgradeProgress progress, int to) throws FileFixException {
		return real().fix(world, data, progress, to);
	}

	@Override
	public void applyFileFixers(UpgradeProgress progress, int from, int to, Path world) throws IOException {
		real().applyFileFixers(progress, from, to, world);
	}
}
