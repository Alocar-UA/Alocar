package pt.ua.deti.tqs.p11.simulator.alocar;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import pt.ua.deti.tqs.p11.simulator.telemetry.Position;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads what the Alocar backend announces about a scooter on {@code
 * fleet/{fleetId}/vehicles/{vehicleId}/assignment}. The topic and its message are an Alocar
 * addition, not part of the contract (README, "Following the app's fleet").
 */
public class AssignmentMessageReader {

  private static final Pattern TOPIC =
      Pattern.compile("fleet/[^/]+/vehicles/([A-Za-z0-9_-]{1,64})/assignment");
  private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  private final JsonMapper jsonMapper;

  public AssignmentMessageReader(JsonMapper jsonMapper) {
    this.jsonMapper = jsonMapper;
  }

  /**
   * @throws IllegalArgumentException if it is not an assignment topic
   */
  public String vehicleOf(String topic) {
    Matcher matcher = TOPIC.matcher(topic);
    if (!matcher.matches()) {
      throw new IllegalArgumentException("not an assignment topic: " + topic);
    }
    return matcher.group(1);
  }

  /**
   * @return the assignment, or empty when the message is, which says that the scooter left the
   *     fleet
   * @throws IllegalArgumentException if the topic or the message is not valid; the message says why
   */
  public Optional<Assignment> read(String topic, String payload) {
    String vehicleId = vehicleOf(topic);
    if (payload.isEmpty()) {
      return Optional.empty();
    }
    JsonNode data = parse(payload).path("data");
    JsonNode hubId = data.path("hubId");
    if (!hubId.isString() || !IDENTIFIER.matcher(hubId.asString()).matches()) {
      throw new IllegalArgumentException("data.hubId must be an identifier (was " + hubId + ")");
    }
    JsonNode inUse = data.path("inUse");
    if (!inUse.isBoolean()) {
      throw new IllegalArgumentException("data.inUse must be true or false (was " + inUse + ")");
    }
    return Optional.of(
        new Assignment(
            vehicleId, hubId.asString(), position(data.path("position")), inUse.asBoolean()));
  }

  private JsonNode parse(String payload) {
    try {
      return jsonMapper.readTree(payload);
    } catch (JacksonException e) {
      throw new IllegalArgumentException("payload is not valid JSON", e);
    }
  }

  private static Position position(JsonNode position) {
    if (position.isNull() || position.isMissingNode()) {
      return null;
    }
    if (!position.path("lat").isNumber() || !position.path("lon").isNumber()) {
      throw new IllegalArgumentException(
          "data.position must have lat and lon (was " + position + ")");
    }
    // Position refuses coordinates outside the Earth.
    return new Position(position.path("lat").asDouble(), position.path("lon").asDouble());
  }
}
