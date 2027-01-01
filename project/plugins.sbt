addSbtPlugin("io.gatling"    % "gatling-sbt"  % "4.19.1")
addSbtPlugin("org.scalameta" % "sbt-scalafmt" % "2.6.2")

// sbt-schema-registry-plugin 2.x runs on sbt 2 and brings Confluent's Schema Registry client.
addSbtPlugin("org.galaxio" % "sbt-schema-registry-plugin" % "2.0.0")
resolvers += "Confluent" at "https://packages.confluent.io/maven/"
