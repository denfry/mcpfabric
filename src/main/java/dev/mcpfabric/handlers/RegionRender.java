package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.McpFabric;
import dev.mcpfabric.ServerHolder;
import dev.mcpfabric.bridge.MainThread;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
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
		if (!view.equals("top") && !view.equals("front") && !view.equals("side") && !view.equals("iso") && !view.equals("hillshade")) {
			throw RpcException.badRequest("view must be top, front, side, iso or hillshade.");
		}
		String dimension = ctx.optString("dimension", null);
		RegionBox box = RegionBox.read(ctx);
		String previewId = ctx.optString("previewId", null);
		int[] colors = MainThread.call(server, McpFabric.config().callTimeoutMs,
				() -> capture(Levels.resolve(server, dimension), box, previewId));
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

	private static int[] capture(ServerLevel level, RegionBox b, String previewId) throws RpcException {
		EditJob preview = EditJobs.preview(level, previewId);
		RegionAccess.check(level, b);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int[] colors = new int[b.volume()];
		for (int i = 0; i < colors.length; i++) {
			RegionAccess.at(pos, b, i);
			MapColor color = EditJobs.projected(level, pos, preview).getMapColor(level, pos);
			if (color != MapColor.NONE) colors[i] = 0xff000000 | color.col;
		}
		return colors;
	}
}
