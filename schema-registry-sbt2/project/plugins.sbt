// sbt-schema-registry-plugin 2.x runs on sbt 2 only. This is a pre-release and it only downloads, so the sbt 1 build
// of the repository registers the schema with 1.x. The candidate check of the plugin takes the build it checks in place
// of this version, with candidate.sbt next to this file (../../scripts/candidate.sh).
addSbtPlugin("org.galaxio" % "sbt-schema-registry-plugin" % "2.0.0-M1")

// The plugin brings the Schema Registry client of Confluent.
resolvers += "Confluent" at "https://packages.confluent.io/maven/"
