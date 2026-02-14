package livingsettlements.ui;

import java.util.List;
import java.util.WeakHashMap;
import livingsettlements.relationship.AttractionUtil;
import livingsettlements.relationship.SexualPreference;
import livingsettlements.relationship.TraitInstance;
import livingsettlements.relationship.PersonalityUtil;
import necesse.engine.localization.message.LocalMessage;
import necesse.engine.localization.message.StaticMessage;
import necesse.entity.mobs.friendly.human.humanShop.HumanShop;
import necesse.gfx.forms.ContainerComponent;
import necesse.gfx.forms.presets.containerComponent.mob.DialogueForm;
import necesse.gfx.forms.presets.containerComponent.mob.ShopContainerForm;
import necesse.inventory.container.mob.ShopContainer;

public class PersonalityFormHelper {

    private static final WeakHashMap<ShopContainerForm<?>, DialogueForm> cache = new WeakHashMap<ShopContainerForm<?>, DialogueForm>();

    public static void addDialogueOption(final ShopContainerForm<?> form) {
        try {
            Object container = form.getContainer();
            if (container == null) return;

            final ShopContainer shopContainer = (ShopContainer) container;
            if (shopContainer.happinessModifiers == null) return;

            final HumanShop humanShop = shopContainer.humanShop;
            form.dialogueForm.addDialogueOption(
                    new LocalMessage("livingsettlements", "personalitybutton"),
                    () -> showPersonalityForm(form, humanShop)
            );
        } catch (Exception e) {
            // Never break vanilla dialogue
        }
    }

    public static void showPersonalityForm(final ShopContainerForm<?> form, final HumanShop humanShop) {
        try {
            DialogueForm personalityForm = cache.get(form);
            if (personalityForm == null) {
                personalityForm = form.addComponent(new DialogueForm("personality", form.width, form.height, null, null));
                cache.put(form, personalityForm);
            }

            final DialogueForm pForm = personalityForm;

            pForm.reset(form.header, (content, flow) -> {
                // Personality section
                DialogueForm.addText(content, flow, new LocalMessage("livingsettlements", "personalityheader"));
                flow.next(4);

                List<TraitInstance> traits = PersonalityUtil.getTraits(humanShop.settlerSeed);
                for (TraitInstance ti : traits) {
                    String intensityKey = "intensity_" + ti.getIntensityLabel().toLowerCase();
                    String intensityLabel = new LocalMessage("livingsettlements", intensityKey).translate();
                    String traitLabel = new LocalMessage("livingsettlements", "trait_" + ti.trait.localeKey).translate();
                    DialogueForm.addText(content, flow,
                            new StaticMessage(intensityLabel + " " + traitLabel),
                            15, content.getWidth() - 20);
                }

                flow.next(10);

                // Attraction preference
                SexualPreference pref = AttractionUtil.getPreference(humanShop.settlerSeed);
                String prefLabel = new LocalMessage("livingsettlements", "attractionlabel").translate();
                String prefValue = new LocalMessage("livingsettlements", pref.localeKey).translate();
                DialogueForm.addText(content, flow,
                        new StaticMessage(prefLabel + ": " + prefValue),
                        15, content.getWidth() - 20);

                // Read from client cache (synced from server via packet)
                ClientRelationshipCache.CachedData cached = ClientRelationshipCache.get(humanShop.getUniqueID());

                // Partner status
                if (cached != null && cached.partnerName != null) {
                    String partnerLabel = new LocalMessage("livingsettlements", "partnerlabel", "name", cached.partnerName).translate();
                    DialogueForm.addText(content, flow,
                            new StaticMessage(partnerLabel),
                            15, content.getWidth() - 20);
                }

                flow.next(10);

                // Relationships section
                DialogueForm.addText(content, flow, new LocalMessage("livingsettlements", "relationshipsheader"));
                flow.next(4);

                boolean showedRelationships = false;

                if (cached != null && cached.names.length > 0) {
                    for (int i = 0; i < cached.names.length; i++) {
                        String label = getRelationshipLabel(cached.scores[i], cached.isPartner[i]);
                        int scoreInt = Math.round(cached.scores[i]);
                        String scoreStr = scoreInt >= 0 ? "+" + scoreInt : String.valueOf(scoreInt);
                        String line = cached.names[i] + " (" + label + ", " + scoreStr + ")";
                        DialogueForm.addText(content, flow,
                                new StaticMessage(line),
                                15, content.getWidth() - 20);
                    }
                    showedRelationships = true;
                }

                if (!showedRelationships) {
                    DialogueForm.addText(content, flow,
                            new LocalMessage("livingsettlements", "norelationships"),
                            15, content.getWidth() - 20);
                }
            });

            pForm.addDialogueOption(new LocalMessage("ui", "backbutton"), () -> form.makeCurrent(form.dialogueForm));
            pForm.setHeight(Math.max(pForm.getContentHeight() + 5, form.height));

            form.makeCurrent(pForm);
            ContainerComponent.setPosFocus(pForm);
        } catch (Exception e) {
            // Never break vanilla
        }
    }

    private static String getRelationshipLabel(float score, boolean isMutualPartner) {
        if (isMutualPartner) return new LocalMessage("livingsettlements", "rel_partner").translate();
        if (score >= 80) return new LocalMessage("livingsettlements", "rel_bestfriend").translate();
        if (score >= 50) return new LocalMessage("livingsettlements", "rel_closefriend").translate();
        if (score >= 20) return new LocalMessage("livingsettlements", "rel_friend").translate();
        if (score >= 5) return new LocalMessage("livingsettlements", "rel_acquaintance").translate();
        if (score > -5) return new LocalMessage("livingsettlements", "rel_neutral").translate();
        if (score > -20) return new LocalMessage("livingsettlements", "rel_annoyed").translate();
        if (score > -50) return new LocalMessage("livingsettlements", "rel_disliked").translate();
        return new LocalMessage("livingsettlements", "rel_rival").translate();
    }
}
