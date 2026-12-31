# Semantic Graph Composer 0.1.0, released ????-??-??

## Summary

The spec-driven skeleton and the first slice: annotations compiled into a semantic model and an OWL ontology,
translated into SQL and into Apache AGE's property graph, with Hibernate and Spring Boot on SQL Gateway Composer.

## Features

* 001: Bootstrap the Semantic Graph Composer
* GH-1: Prove the Generated Statements through a Real Gateway
* GH-3: Test the Library at Every Level against the Gateway
* GH-5: Give Client Applications the Test Kit of the Library
* GH-7: Specify the Driving Example from the Book
* GH-9: Derive Scenarios from Backlog Acceptance Criteria
* GH-11: Generate the Semantic Model from the Specification
* GH-13: Apply the Relational Schema through the Gateway
* GH-15: Generate the Migration from the Change of the Semantic Model
* GH-17: Refuse Removing a Deprecated Element the Client Still Uses
* GH-19: Write Aggregates Asynchronously with Idempotency Keys
* GH-23: Switch a Client Application to a New Model Version through the Gateway
* GH-25: Answer a Conflicting Asynchronous Save
* GH-30: Record the Domain Events of Every Aggregate
* GH-32: Demonstrate a Client Application Generated from Its Backlog: Money Trail
* GH-34: Print the Bank's Money Flow Reports in the Demo
* GH-36: Guide Client Developers through the Aggregate Repository
* GH-38: Pin the Gateway That Refuses a Different Resend
* GH-40: Refuse a Save That Changes No Row
* GH-42: Give an Asynchronous Save a Deadline
* GH-44: Keep a Deleted Aggregate as a Tombstone
* GH-46: Refuse Changes to an Append-Only Aggregate
* GH-48: Keep the Gateway Log of Every Integration Test Class
* GH-52: Declare Enumerations in the Semantic Model
* GH-55: Deploy the Demo and Its Gateways through a Safe Pipeline
* GH-57: Use Money Trail in the Browser (and run the local deployment on one gateway instance)
* GH-59: Guard the Repository against Leaked Secrets
* GH-61: Keep the Generated Asynchronous Writes Deterministic (and clean up and rebuild Money Trail's demo data)
* GH-63: Create the Version Guard in the Generated Migration
* GH-65: Refuse to Rewrite a Migration a Deployment Applied (Money Trail moves to release 3)
* GH-67: Tell a Caller Whether to Retry, Find Again, or Stop
* GH-69: Keep Every Test Away from the Developer's Cloud Credentials
* GH-73: Provision One Workspace on a Local Cluster
* GH-75: Register an Account at the First Login
* GH-77: Log a Workspace in with Its Client's Token
* GH-79: Show the Workspace in the Admin UI
* GH-81: Keep a Workspace Application's Connections Alive across Token Renewals
* GH-75, GH-77, GH-79: Register an Account and Keep Its Workspace to It (its three slices)
* GH-83: Install the Workspace Studio with Its Helm Chart
* GH-85: Narrow the Studio's Rights on Secrets
* GH-87: Refuse Other Accounts at a Workspace's Address
* GH-89: Keep the Studio and Every Workspace to Their Allowed Traffic
* GH-83, GH-85, GH-87, GH-89: Install a Self-Hosted Workspace Studio with Its Helm Chart (its four slices)
* GH-91: Quote Every Name the Library Writes into Its SQL
* GH-93: Trace Every Concept from Specification to Code
* GH-95: Switch Between the Gateway and the Database's Own Driver by the JDBC URL
* GH-97: Find and Choose the SQL Generation of the Database as a Plugin
* GH-99: Run the Driving Example on the Database's Own Driver
* GH-101: Create the Property Graph through the Gateway
* GH-103: Research SPARQL and Cypher as Query Languages of the Semantic Graph (the report, the probe, ADR-42 changed,
  ADR-57)
* GH-105: Follow Transitive Relationships with Recursive SQL (the reached set in WITH RECURSIVE, path lengths,
  E-SGR-TRN-6 and -7, the query limits E-SGR-SPR-33 to -35)
* GH-107: Answer Graph Queries in a Subset of openCypher with the SQL of Each Database (a `QueryLanguage` plugin,
  `semantic-graph-opencypher`, `SemanticGraphTemplate.query(language, text, parameters)` under the same limits, the
  refusals `E-SGR-TRN-8` to `-15` and `E-SGR-SQL-13`; Apache AGE removed, ADR-7 rejected; the test kit on PostgreSQL 19;
  Money Trail's fixtures through the aggregate repository).
* GH-71: Run Only the Scenarios a Change Can Affect (with the test gateway started once per test JVM)

## Refactoring

* GH-27: Check Every Change Locally and Run CI Once a Day
