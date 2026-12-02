package sh.orbis.orbavatars.avatar;

import org.bson.BsonDocument;

import java.util.UUID;

public final class Avatar {
    public UUID ID;
    public String name;
    public BsonDocument appearance;
    public BsonDocument inventory;
}
