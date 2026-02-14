package livingsettlements.patches;

import livingsettlements.ui.PersonalityFormHelper;
import necesse.engine.modLoader.annotations.ModMethodPatch;
import necesse.gfx.forms.presets.containerComponent.mob.ShopContainerForm;
import net.bytebuddy.asm.Advice;

@ModMethodPatch(target = ShopContainerForm.class, name = "setupExtraDialogueOptions", arguments = {})
public class ShopContainerFormPatch {

    @Advice.OnMethodExit
    static void onExit(@Advice.This ShopContainerForm<?> form) {
        try {
            PersonalityFormHelper.addDialogueOption(form);
        } catch (Exception e) {
            // Never break vanilla dialogue
        }
    }
}
