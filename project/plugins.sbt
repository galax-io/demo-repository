resolvers ++= Seq(
  "Confluent" at "https://packages.confluent.io/maven/",
)

addSbtPlugin("io.gatling"    % "gatling-sbt"                % "4.19.1")
addSbtPlugin("org.scalameta" % "sbt-scalafmt"               % "2.6.2")
addSbtPlugin("org.galaxio"   % "sbt-schema-registry-plugin" % "1.12.0")
