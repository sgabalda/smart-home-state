package calespiga.mqtt.victron

import munit.FunSuite

class VictronMqttConsumerSuite extends FunSuite {

  test("subscription topics replace portal ID placeholders") {
    assertEquals(
      VictronMqttConsumer.subscriptionTopics(
        "portal-123",
        "N/{portalId}/#, N/{portalId}/system/0/#"
      ),
      Vector("N/portal-123/#", "N/portal-123/system/0/#")
    )
  }

  test("subscription topics omit empty filters") {
    assertEquals(
      VictronMqttConsumer.subscriptionTopics("portal-123", " , "),
      Vector.empty
    )
  }
}
