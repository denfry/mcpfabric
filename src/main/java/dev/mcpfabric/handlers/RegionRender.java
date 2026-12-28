package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.McpFabric;
import dev.mcpfabric.ServerHolder;
import dev.mcpfabric.bridge.MainThread;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.RegionImage.Box;
import dev.mcpfabric.handlers.support.Gates;
import dev.mcpfabric.handlers.support.Levels;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.MapColor;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** A bounded block snapshot. Only capture() touches the level. */
final class RegionRender {
	private RegionRender() {}

	static JsonObject render(RpcContext ctx) throws RpcException {
		Gates.vision();
		MinecraftServer server = ServerHolder.get();
		if (server == null) throw RpcException.noServer();
		String view = ctx.optString("view", "top");
		if (!view.equals("top") && !view.equals("front") && !view.equals("side") && !view.equals("iso")) {
			throw RpcException.badRequest("view must be top, front, side or iso.");
		}
		String dimension = ctx.optString("dimension", null);
		Box box = RegionImage.bounds(ctx.getVec3("from"), ctx.getVec3("to"));
		int[] colors = MainThread.call(server, McpFabric.config().callTimeoutMs,
				() -> capture(Levels.resolve(server, dimension), box));
		BufferedImage image = RegionImage.draw(colors, box.width(), box.height(), box.depth(), view);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (var stream = new MemoryCacheImageOutputStream(bytes)) {
			if (!ImageIO.write(image, "png", stream)) throw new IOException();
		} catch (IOException e) {
			throw new RpcException("internal", "Could not encode region PNG.");
		}
		JsonObject result = new JsonObject();
		result.addProperty("format", "png");
		result.addProperty("view", view);
		result.addProperty("width", image.getWidth());
		result.addProperty("height", image.getHeight());
		result.addProperty("base64", Base64.getEncoder().encodeToString(bytes.toByteArray()));
		return result;
	}

	private static int[] capture(ServerLevel level, Box b) throws RpcException {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int cx = b.x() >> 4; cx <= (b.x() + b.width() - 1) >> 4; cx++) {
			for (int cz = b.z() >> 4; cz <= (b.z() + b.depth() - 1) >> 4; cz++) {
				if (!level.hasChunkAt(pos.set(cx << 4, b.y(), cz << 4))) {
					throw RpcException.notFound("Region includes an unloaded chunk.");
				}
			}
		}
		int[] colors = new int[b.width() * b.height() * b.depth()];
		int index = 0;
		for (int y = 0; y < b.height(); y++) {
			for (int z = 0; z < b.depth(); z++) {
				for (int x = 0; x < b.width(); x++) {
					pos.set(b.x() + x, b.y() + y, b.z() + z);
					MapColor color = level.getBlockState(pos).getMapColor(level, pos);
					if (color != MapColor.NONE) colors[index] = 0xff000000 | color.col;
					index++;
				}
			}
		}
		return colors;
	}
}
