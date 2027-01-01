// sbt-schema-registry-plugin 2.x runs on sbt 2 only. The candidate check of the plugin takes the build it checks in place
// of this version, with candidate.sbt next to this file (../../scripts/candidate.sh).
addSbtPlugin("org.galaxio" % "sbt-schema-registry-plugin" % "2.0.0")

// The plugin brings the Schema Registry client of Confluent.
resolvers += "Confluent" at "https://packages.confluent.io/maven/"
