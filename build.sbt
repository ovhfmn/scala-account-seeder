import sbtassembly.AssemblyPlugin.autoImport.*

ThisBuild / version := "0.1.0-SNAPSHOT"

ThisBuild / scalaVersion := "3.3.7"

val CirceVersion = "0.14.6"
val Http4sVersion = "0.23.23"

val scala3Version = "3.3.7"

lazy val root = (project in file("."))
  .settings(
    name         := "scala-account-seeder",

    libraryDependencies ++= Seq(
      // Effects
      "org.typelevel"  %% "cats-effect"         % "3.5.4",

      // Streaming
      "co.fs2"         %% "fs2-io"              % "3.10.2",

      // HTTP Client
      "org.http4s"     %% "http4s-ember-client" % Http4sVersion,
      "org.http4s"     %% "http4s-circe"        % Http4sVersion,

      // JSON
      "io.circe"       %% "circe-generic"       % CirceVersion,
      "io.circe"       %% "circe-literal"       % CirceVersion,

      // Logging
      "org.typelevel"  %% "log4cats-slf4j"      % "2.7.0",
      "ch.qos.logback"  % "logback-classic"     % "1.5.6"
    ),

    assembly / assemblyMergeStrategy := {
      case PathList("META-INF", "services", _*) => MergeStrategy.concat
      case PathList("META-INF", _*)             => MergeStrategy.discard
      case "reference.conf"                     => MergeStrategy.concat
      case _                                    => MergeStrategy.first
    },

    assembly / mainClass := Some("seeder.Main")
  )