package chiefnavigator.campaign;

import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;

/**
 * Pagasae's retired cloud decks (December 16 to 17, 2026); they became Sanzu's
 * (SanzuCloudDecks). Draws nothing. Kept, with its entity type, so a save made with them
 * still loads; PagasaeCloudDecks then removes the entity.
 */
public final class PagasaeCloudDeckPlugin extends BaseCustomEntityPlugin {
    /** Saved by the old version. */
    private float elapsed = 0f;
}
