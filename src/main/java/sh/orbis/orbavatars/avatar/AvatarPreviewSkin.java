package sh.orbis.orbavatars.avatar;

import com.hypixel.hytale.protocol.PlayerSkin;

public final class AvatarPreviewSkin {
    private AvatarPreviewSkin() {}

    public static PlayerSkin create() {
        PlayerSkin skin = new PlayerSkin();
        skin.bodyCharacteristic = "Default.11";
        skin.underwear = "Boxer.Grey";
        skin.face = "Face_Neutral";
        skin.eyes = "Medium_Eyes.Brown";
        skin.ears = "Default";
        skin.mouth = "Mouth_Default";
        return skin;
    }
}
