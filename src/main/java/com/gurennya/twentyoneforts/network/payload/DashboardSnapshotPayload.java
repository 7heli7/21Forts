package com.gurennya.twentyoneforts.network.payload;

import com.gurennya.twentyoneforts.TwentyOneForts;
import com.gurennya.twentyoneforts.network.dto.ChunkCellDto;
import com.gurennya.twentyoneforts.network.dto.WarSummaryDto;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record DashboardSnapshotPayload(
        int centerChunkX,
        int centerChunkZ,
        int radius,
        String myTownName,
        double myTownBalance,
        boolean myTownStaff,
        boolean myTownLocked,
        List<ChunkCellDto> cells,
        List<WarSummaryDto> wars
) implements CustomPacketPayload {

    public static final Type<DashboardSnapshotPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(TwentyOneForts.MODID, "dashboard_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DashboardSnapshotPayload> STREAM_CODEC =
            StreamCodec.of(DashboardSnapshotPayload::encode, DashboardSnapshotPayload::decode);

    private static void encode(RegistryFriendlyByteBuf buf, DashboardSnapshotPayload p) {
        buf.writeInt(p.centerChunkX);
        buf.writeInt(p.centerChunkZ);
        buf.writeVarInt(p.radius);
        buf.writeUtf(p.myTownName);
        buf.writeDouble(p.myTownBalance);
        buf.writeBoolean(p.myTownStaff);
        buf.writeBoolean(p.myTownLocked);

        buf.writeVarInt(p.cells.size());
        for (ChunkCellDto cell : p.cells) cell.write(buf);

        buf.writeVarInt(p.wars.size());
        for (WarSummaryDto war : p.wars) war.write(buf);
    }

    private static DashboardSnapshotPayload decode(RegistryFriendlyByteBuf buf) {
        int cx = buf.readInt();
        int cz = buf.readInt();
        int radius = buf.readVarInt();
        String townName = buf.readUtf();
        double balance = buf.readDouble();
        boolean staff = buf.readBoolean();
        boolean locked = buf.readBoolean();

        int cellCount = buf.readVarInt();
        List<ChunkCellDto> cells = new ArrayList<>(cellCount);
        for (int i = 0; i < cellCount; i++) cells.add(ChunkCellDto.read(buf));

        int warCount = buf.readVarInt();
        List<WarSummaryDto> wars = new ArrayList<>(warCount);
        for (int i = 0; i < warCount; i++) wars.add(WarSummaryDto.read(buf));

        return new DashboardSnapshotPayload(cx, cz, radius, townName, balance, staff, locked, cells, wars);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}