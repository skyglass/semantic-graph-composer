@pending
Feature: governance-policy-publisher
  A concept or attribute must carry governance policies, such as personal data under the GDPR and the team that reviews access to it, published in the ontology as ODRL policies, so that SQL Gateway Composer can enforce them and a client application can ask which data a policy governs.

  @id:scn~semantic-model.governance-policy-publisher-publish-a-personal-data-policy~1
  # Covers: req~attach-governance-policies-to-concepts-and-attributes~1
  Scenario: Publish a personal-data policy
    Given the attribute "email" of "Customer" is personal data under "GDPR", reviewed by the team "Security"
    When the build publishes the ontology
    Then the ontology has an ODRL policy on "Customer.email" that names "GDPR" and "Security"

  @id:scn~semantic-model.governance-policy-publisher-list-what-a-policy-governs~1
  # Covers: req~attach-governance-policies-to-concepts-and-attributes~1
  Scenario: List what a policy governs
    Given the attributes "email" and "birthDate" of "Customer" are personal data under "GDPR"
    When the client application asks which attributes "GDPR" governs
    Then the answer holds "Customer.email" and "Customer.birthDate"
