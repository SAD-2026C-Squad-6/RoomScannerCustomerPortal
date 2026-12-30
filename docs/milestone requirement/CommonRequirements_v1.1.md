# RoomScanner — Common Requirements

> **Auto-converted from `CommonRequirements_v1.1.pdf`** for AI/text access (15 pages). The PDF remains the source of truth; tables/layout are flattened to text here.
>
> **Changes since v1.0** (the old version is in `docs/archive/old-srs/CommonRequirements_v1.0.md`):
> - The **Project Charter** is submitted **with** Milestone 1, inside the squad's final deliverable ZIP on GitHub, not before it (amendment on the cover page; TW-E04). M1-D02 and penalty P4 still say "before Milestone 1"; the amendment overrides them.
> - TW-E02/E03 renumbered: the Contribution Declaration includes proof of GitHub contribution, and the full name of any member whose GitHub username lacks their first and last name.
> - DEP-U06 (Kubernetes) marked as bonus; the single-machine example now names CP and PP.

---

RoomScanner System
Common Technical Requirements Specification
Milestone 1 submission date: 4 Dec 2026 at 18:00 Milestone 2 submission date: 13 Jan 2027 at 18:00
Contents
1. Purpose and Scope ................................................................................................................... 2 2. Milestone 1 Design and Presentation...................................................................................... 2
2.1. C4 Diagrams........................................................................................................................ 3 3. Milestone 2 Implementation and Presentation ...................................................................... 4 4. Teamwork and Contribution .................................................................................................. 5
4.1. Project Board Stages ........................................................................................................... 5 4.2. Simplex Workflow, Records, and Contribution.................................................................. 6 4.3 Medium Timely Records and Typed Contracts ................................................................... 8 4.4 Ultimo Definition of Done and Board Discipline ................................................................ 8 4.5. Submission and Contribution Evidence .............................................................................. 8 4.6. Contribution Requirements ............................................... Error! Bookmark not defined. 5. Architecture and Technology.................................................................................................. 9 5.1. Backend Simplex N Tier ..................................................................................................... 9 5.2. Backend Medium Modular Monolith.................................................................................. 9 5.3. Backend Ultimo Microservices ......................................................................................... 10 5.4. Frontend Layer Rules at All Levels .................................................................................. 11 5.5. Frontend Simplex N Tier .................................................................................................. 11 5.6. Frontend Medium Modularized Components ................................................................... 12 5.7. Frontend Ultimo Headless Components ........................................................................... 12 6. Deployment ............................................................................................................................. 12 6.1 Simplex Single Machine .................................................................................................... 13 6.2 Medium Multiple Machines ............................................................................................... 13 6.3 Ultimo Five Machines per Team........................................................................................ 13 7. System Integration ................................................................................................................. 14 7.1 Simplex Standalone Mock Integration ............................................................................... 14 7.2 Medium Authorized Partner REST APIs ........................................................................... 14 7.3 Ultimo Kafka Request and Response................................................................................. 14 8. Penalty ..................................................................................................................................... 15
Page 1


Amendment Summary
1/ The Project Charter is submitted on the deadline of Milestone 1, NOT before it.
1. Purpose and Scope
This document defines the design and implementation milestones, contribution, teamwork, architecture, and deployment requirements applied to a team. Use it to plan the project and prepare evidence for assessment.
In this project, your squad will develop a Customer Portal Platform named RoomScanner to enable booking accommodations for their travel at a particular country. Each squad is assigned a sub-region (e.g., South East Asia, West Europe) and must select at least two countries to provide the room booking services; accommodation providers offer rooms at locations in that country.
RoomScanner has two subsystems: Customer Portal (CP) and Provider Portal (PP) are separate subsystems forming one squad's ecosystem. Each team is responsible for developing a subsystem. The SRS of each subsystem is provided in separate files. One advanced requirement is to provide a Cross-ecosystem operations with a shared Property Management System (PMS) to store accommodations available for booking by all joined RoomScanner from different squad(s). An example in practice is a room created in Booking.com is visible and bookable in Agoda.
The feature groups below apply the approved complexity patterns to their domain roles. There is no blanket rule that every tier accumulates: token formats, payment simulation and architectural styles have explicit replacements.
For implementation details left unspecified, teams document fields, access scope, criteria, limits, aggregation rules and failure behavior in their design and agreed API contract.
Simplex, Medium, and Ultimo identify feature-specific achievement requirements. Preserve applicable behavior when refining a feature. Where a higher tier replaces an implementation, demonstrate the replacement rather than both versions.
Choose technologies that support the selected architectures:
a) Frontend: React-based frameworks, such as React, Vite, or Next.js b) Backend: Spring Boot, Nest.js, or Node.js with ExpressJS c) Database: MySQL, MongoDB, or PostgreSQL; d) Redis for Caching and Kafka for message-broker integrations and cross-
microservice communications; e) Containerization: Docker and Docker Compose, for the required containerization. f) Kubernetes is a bonus microservice orchestration tool.
2. Milestone 1 Design and Presentation
Milestone 1 presents the proposed subsystem design and its integration with the partner subsystem. Submission dates are supplied by the lecturer; the relative deadlines below remain applicable.
Select backend and frontend architecture levels independently. Apply each feature's stated tier rules and replacements; do not assume that every higher-level feature or architecture requires every lower-level implementation.
Page 2


ID M1-D01 M1-D02 M1-P01 M1-P02
M1-P03 M1-P04

Requirement
Submit the design report, a complete data model, and the required C4 diagrams stated in Section 2.1. Explain entities, relationships, and feature coverage. Data-model completeness is assessed; justify database and architectural decisions during the presentation.
Submit the Project Charter before Milestone 1. Prepare the milestone API contract, GitHub task records, stand-up minutes, Sprint review evidence, and accurate contribution declaration according to the Teamwork requirements.
Ensure the data model supports required features through its entities, data, and relationships.
Container Diagrams shall support tracing representative feature workflows through frontend and backend layers, modules, services, and data stores, along with partner and external-system interactions where applicable.
Optionally, you can document explanations of design decisions in your report to consistently justify the submitted architecture diagrams and data model during the interview.
Justify two advantages and two limitations from the architecture and data model designs for each of the following software qualities: maintainability, extensibility, resilience, scalability, security, and performance. Use concrete examples from the proposed system to explain each aspect's benefits and trade-offs.
Prepare professional, clearly organized, readable presentation materials, including the data model, diagrams, report, and any slides. Use consistent terminology and design details, and locate and display relevant files smoothly during the presentation.

Required evidence: Design report and complete data model; the exact diagram set specified under Architecture; presentation with feature traces and six quality-attribute justifications; Project Charter; API contract and teamwork/contribution records. The Deployment task stage is not required for Milestone 1.
2.1. C4 Diagrams
Each team submits one backend container diagram, one frontend container diagram, two backend component diagrams, and two frontend component diagrams.
For these project diagrams, select the relevant N-Tier layer, module, or microservice as the component-diagram focus. Show internal components and use clear boundaries for directly connected subsystems, containers, and external systems.

Page 3


ID ARCH-D01
ARCH-D02
ARCH-D03 ARCH-D04 ARCH-D05 ARCH-D06

Requirement
Use the C4 model and submit exactly one backend container diagram and one frontend container diagram. Show frontend/backend overall architecture, supporting infrastructure, data storage, partner connections, and directly used external systems, clearly distinguishing subsystem boundaries.
Submit exactly two backend component diagrams. Select two modules, microservices, or N-Tier layers whose internal components communicate with each other AND interact with the partner subsystem AND an external system. Show relevant paths and receiving elements.
Submit exactly two frontend component diagrams. For N-Tier, select UI and hook layers; for modularized components, select two related businessdomain components or one business domain and one reusable components; for headless components, select a business-domain component and its headless component. Show communication paths and receiving elements.
Keep abstraction levels consistent. For component diagrams, detail internal structures of a selected component. Show other containers, the partner subsystem, and external systems as abstract containers with no internal architecture.
Include brief component/container responsibilities, applied technology, and communication channels applying REST, Socket, or Kafka protocols.
Make diagrams clear and consistent with the selected frontend/backend architectures, and layer/module/service boundaries.

3. Milestone 2 Implementation and Presentation

Milestone 2 delivers the implemented subsystem and demonstrates its required features, partner interfaces, selected architecture, and deployment. Except the API Contract, no report is required in this Milestone.

ID

Requirement

M2-D01

Submit the implementation, API contract, deployment evidence, and teamwork/contribution records. Demonstrate the required feature workflows and agreed partner interfaces in the deployed environment.
Include GitHub contribution evidence in the contribution declaration. Only publish the repository within 24 hours before the deadline to extract the GitHub usage report. Map the full name of each member to their GitHub username in the repository.

M2-D02

Submit the squad's final deliverable with items stated in M2-D01 as a ZIP file on GitHub.

Page 4


ID M2-P01 M2-P02 M2-P03 M2-P04

Requirement
During the interview, each member is required to justify the advantages and limitations of the delivered architecture and implementation. Use concrete examples to explain the selected approaches' benefits, trade-offs, and constraints.
Explain how the system functions while demonstrating required features, including end-to-end workflows, processing, selected algorithms, data exchanges, outputs, and interactions with partner subsystems or external systems where applicable.
Explain the implemented frontend and backend architectures, main component responsibilities, communication, and rationale behind the architectural decisions.
Prepare and verify the demonstration environment and demo data before presenting. The demonstration must run without unexpected bugs that disrupt features or cause incorrect results, including crashes, unhandled errors, broken workflows, or incorrect outputs.

Required evidence: Running deployed subsystem; successful feature and integration demonstrations; source and documentation in GitHub; updated design materials; API contracts; contribution and teamwork records; squad final-deliverable ZIP submitted to Canvas.

4. Teamwork and Contribution
Manage the project in GitHub throughout each milestone. Use the workflow stages below, with Documentation as a supporting column for records rather than a replacement for task review, staging, or completion.
Every Squad must maintain an API-contract as a separate repository of the Squad’s organization to communicate services that each team provides to the other. The deadline is 18:00 on Friday of the second week before the Milestone submission. For example, Milestone 1 dues on Week 6, thus the API contract must be uploaded before 18:00 on Friday of Week 4. Submission of Peer review, contribution declaration, and standup meeting minutes deadlines are relative to their stated events.
4.1. Project Board Stages

Stage

Expectation

Include all identified features, enhancements, bug fixes, and technical Product Backlog tasks. Continuously refine and prioritize them so the most valuable work is
addressed first.

Sprint Backlog

Select Product Backlog items for the Sprint and divide them into manageable tasks. From this stage onward, every task must have an assignee, deadline, cost/effort estimate, and Definition of Done as checklist items.

Page 5


Stage

Expectation

In-Progress

Move a task here when development, testing, documentation, or implementation begins. Update its status regularly and communicate issues affecting completion.

Review

Move completed work here for peer review. Appoint a reviewer into the task. Address reviewer feedback before moving to the next stage.

Staging

After successful review, integrate the work into the subsystem or ecosystem. Verify correct interactions and absence of regressions.

Deployment

Containerize the application, include completed functionality in the Dockerized deployment, and verify successful execution in the target environment. This stage is not required for Milestone 1.

Done

Complete development, testing, review, integration, and required documentation. Satisfy acceptance criteria and make the work ready for demonstration or release; apply the Milestone 1 Deployment exemption.

Maintain documentation records, including the API contract as a separate Documentation task and at least two stand-up records per week covering each member's
completed work, ongoing work, and blockers.

4.2. Simplex Workflow, Records, and Contribution

ID TW-S01 TW-S02 TW-S03
TW-S04

Requirement
Use GitHub frequently to manage versions of documentation, diagrams, and code, and use GitHub Project Board to organize development tasks into the defined stages.
Maintain one GitHub Organization for the squad. Organize the API contract and both teams' project repositories within that shared organization.
Follow the stage expectations. From Sprint Backlog onward, give every task an assignee, deadline, and cost/effort estimate
Document at least two stand-up meetings each week. Every record must state each member's completed tasks (did), ongoing work (do), and blocking tasks or conditions (blocks). Upload meeting minutes to GitHub Project Board within 24 hours after each meeting.
If the squad experiences system integration issues during the retrospective meeting with the lecturer, the meeting minutes documenting blocking tasks will be analyzed. Any team missing this declaration or responsible for the delay will receive a penalty on their teamwork score.

Page 6


ID TW-S05 TW-S06
TW-S07
TW-S08 TW-S09

Requirement
Conduct a Retrospective and Review at each Sprint's end to demonstrate completed features and evaluate outcomes. Identify effective practices, barriers, risks, and improvements. The Lecturer will arrange one session with the entire Squad on the week before the milestone submission.
For each milestone, document every API supplied to the partner: endpoint, protocol, brief description, and abstract request/response objects. Record the contract as a separate repository in the Squad GitHub Organization by Friday of Week N−2 for submission in Week N; for example, Week 6 submission requires Friday Week 4 documentation of the API contract.
Each member must contribute sufficiently to the team's design and development tasks according to the contribution requirements below:
Producing recognizable deliverables or providing substantial feedback to ALL of the following tasks:
1. Design Data Model 2. Design System Architecture 3. UX/UI Design 4. Technical Report 5. Specialized in Frontend OR Backend OR Full Stack Development
For development tasks, each member is expected to contribute either to individual or pair programming. The amount of fair contribution is determined by the complexity of the supported features and average workload of the entire team. Final contribution assessment and weight distribution of grades for group assignments will be made at the discretion of the course coordinator.
If there has been a problem with group members not completing their allocated tasks, assign another task at a smaller scale and achievable within 48 hours. After this period, if the member does not submit a deliverable with acceptable quality, inform your Course Coordinator as soon as possible so staff can intervene before the problem escalates.
Each member must submit peer-review feedback of maximum one A4 page within 48 hours after the milestone submission deadline. Rate the performance of each team member with a scale of 1 to 5, with 5 as “highly satisfied”. Justify your evaluation for each member.
For each milestone, submit a contribution declaration accurately reflecting every member's contribution and the team’s Project Charter. Report any incorrect information to the Lecturer/Instructor within 24 hours after submission.

Page 7


4.3 Medium Timely Records and Typed Contracts

ID TW-M01 TW-M02 TW-M03

Requirement
For every API endpoint, document JSON request and response structures, including fields and their data types. This adds typed detail to the Simplex abstract request/response contract.
Assign the reviewer alongside the owner on every review task. Every Reviewed Task documents how the owner addresses the feedback of the reviewer.
Completely satisfy TW-S07, TW-S08, and TW-S09: sufficient contribution, peer-review feedback, and accurate contribution declarations with their deadlines.

4.4 Ultimo Definition of Done and Board Discipline

ID TW-U01
TW-U02 TW-U03 TW-U04 TW-U05 TW-U06

Requirement
Give every task a checkbox Definition of Done covering all completion conditions, including testing, review actions in both milestones. In Milestone 2, include deployment Stage for every development task and deployment requirement in the Definition of Done. Complete all applicable items before moving the task to Done.
A Done task is invalid if it skipped required workflow or has an incomplete Definition of Done. Invalid tasks must be strictly less than 10% of all tasks moved to Done during the milestone. The Milestone 1 Deployment exemption does not make a task invalid.
Use GitHub Project Board frequently throughout the milestone for development, communication, and design tasks. Keep information and status accurate and frequently updated.
Document JSON request and response structures, field types, and example JSON objects for every API endpoint. This adds examples to the Medium typed contract.
Satisfy TW-S05, TW-M01, and TW-M03: Sprint Retrospective/Review, timely stand-up uploads, and assignment of reviewers alongside task owners.
Completely satisfy TW-S07, TW-S08, and TW-S09, including their contribution, peer-review, declaration, and correction obligations.

4.5. Submission and Contribution Evidence
Calculate invalid Done tasks as (invalid Done tasks ÷ all tasks moved to Done during the milestone) × 100. A result of 10% or more does not satisfy TW-U02. A similar proportion is

Page 8


applied for all tasks from In Progress to Done to calculate tasks with invalid assignee, deadline, and effort estimations. Preserve evidence that supports the workflow and checklist review.

ID TW-E01 TW-E02 TW-E03

Requirement
Include proof of GitHub contribution in the Contribution Declaration Sheet. If a GitHub username does not contain both the member's first name and last name, state that member's full name.
Set repositories public to collect GitHub contribution evidence, publishing them no earlier than 24 hours before submission.
Submit the squad's final deliverable ZIP file, including the project charter, on GitHub.

5. Architecture and Technology
Select the backend and frontend levels independently; for example, an Ultimo backend may use a Medium frontend. Deploy the frontend and backend as separate systems, with neither embedded inside the other.
N-Tier, modular monolith, and microservice backend styles are alternatives. Frontend styles also replace the lower-level style; common layer rules and explicitly referenced component requirements still apply.

5.1. Backend Simplex N Tier

ID BE-S01 BE-S02 BE-S03 BE-S04

Requirement
Use N-Tier architecture. Give each layer a designated concern and group classes for that concern across business features.
Separate presentation, business logic, and data access. Implement repositories that define and execute reusable queries, separating query execution from Data Access Objects (DAOs).
Organize concerns outside the tiers separately, including cookie configuration, security implementations, and request filters.
Endpoints to Backend Services must be provided using REST API Architecture.

5.2. Backend Medium Modular Monolith

ID BE-M01

Requirement
Use a modular monolith. Give each module a bounded context for a business feature or related feature group, with its internal N-Tier layers or another suitable pattern.

Page 9


ID BE-M02
BE-M03
BE-M04 BE-M05 BE-M06 BE-M07 BE-M08

Requirement
Enforce module layer access: presentation communicates with business logic, which uses repository/data-access functionality. Presentation must not call repository functions directly.
Provide external service APIs for interactions with other modules. Any service used by other modules AND internal module is also placed in an external service API.
Internal service APIs accessible only to the module's presentation layer and internal services. Other modules must not access internal APIs.
Expose internal and external service APIs through interfaces. Presentation and other modules must use the appropriate interfaces rather than directly accessing business-logic implementations.
Return only the data required by frontend requests with Data Transfer Objects (DTOs); do not expose unrelated or unnecessary sensitive data.
Separate internal and external DTOs. Other modules may access external DTOs, while internal DTOs remain accessible only within their owning module.
Shard Primary Resource data and execute queries against relevant shards.
Apply backend caching with Redis to reduce repeated retrieval or computation. Identify cached data, its access path, and the expiry or invalidation behavior used to keep cached results appropriate after underlying changes.

5.3. Backend Ultimo Microservices

ID BE-U01
BE-U02 BE-U03 BE-U04

Requirement
Use microservices with bounded contexts for specific business capabilities or related capability groups. Internally, a service may use N-Tier layers, business-capability modules satisfying BE-M01 to BE-M06 requirements, or another suitable pattern.
Communicate among microservices through the Kafka message broker. API Gateway routing does not replace this broker-based inter-service communication.
Give each microservice ownership of its database or databases and a database connection string specific to that microservice.
Rate-limit requests entering the microservice system. Define the request scope, configured threshold, time window, and response when the limit is exceeded.

Page 10


ID BE-U05 BE-U06
BE-U07 BE-U08 BE-U09

Requirement
Use an API Gateway as a controlled entry point that routes requests to appropriate backend microservices.
Use service discovery to locate available microservice instances. Protect against untrusted services to access the service discovery by enforcing credentials on connection. The API gateway must use discovered service information when routing REST requests.
Handle unavailable backend destinations in a controlled manner through the gateway and service-discovery design, including when no suitable instance is available.
Apply circuit breakers to fail fast for unavailable login service, probe service status, and automatically resume routing to healthy or recovered services.
Communicate with other ecosystems through the Property Management System using a message broker such as Kafka.

5.4. Frontend Layer Rules at All Levels

ID FE-L01
FE-L02 FE-L03 FE-L04
FE-L05

Requirement
Organize the frontend into identifiable UI, hook, and service layers, including within component packages where applicable.
Use the UI layer for rendering, presentation, and user interaction. Obtain behavior and data through the hook layer; do not implement backend communication directly in UI rendering code.
Use the hook layer to coordinate behavior, state access, and service calls.
Encapsulate backend API communication and request/response handling in the service layer.
If global state management is used, place stores, shared-state definitions, and update logic in a separate state-management layer. Hooks coordinate UI access to that layer.

5.5. Frontend Simplex N Tier

ID FE-S01 FE-S02

Requirement
Use N-Tier frontend architecture, grouping code by concern across business features. Include Page, Component, Hook, and Service layers, plus a separate Global State Management layer when global state is used.
Organize utilities and configuration outside those layers separately.

Page 11


ID FE-S03

Requirement
Provide a shared REST HTTP helper class supporting GET, POST, PUT, PATCH, and DELETE, including headers and request bodies. Component services must use it for corresponding REST requests.

5.6. Frontend Medium Modularized Components

ID FE-M01 FE-M02 FE-M03

Requirement
Common display elements, such as buttons and labels, should be defined as configurable reusable components in a separate folder, enabling pages to reuse their styles.
Package each reusable component's HTML/JSX presentation, subcomponents, service calls, event handlers, and CSS where applicable. Place these elements in separate files within the package instead of one component JavaScript file.
Preserve UI, hook, and service separation within component packages. Put backend calls in service files, coordinate behavior through hooks, and keep presentation in UI files and global state in its separate layer.

5.7. Frontend Ultimo Headless Components

ID FE-U01 FE-U02

Requirement
Apply headless UI components to at least two common UI elements from FE-M01 and two business components from FE-M02 that share templates or actions. Allow their presentation to be customized for the page context.
Separate reusable behavior from page-specific rendering while preserving UI, hook, and service boundaries, with global state in its separate layer when used.

6. Deployment
A machine is a distinct physical PC or VM instance. Network-connect deployed machines so that components can perform the required workflows.
The following detailed machine allocation reflects the lecturer-approved values. Frontend/backend separation and each explicitly applicable containerization requirement remain relevant.

Page 12


6.1 Simplex Single Machine

ID DEP-S01

Requirement
The entire ecosystem, including both teams' subsystems and supporting services, may be deployed on one machine.

6.2 Medium Multiple Machines

ID DEP-M01 DEP-M02

Requirement
Distribute the system across multiple connected physical PCs or VMs. For example, the frontend and backend of CP are in one machine; the frontend and backend of PP are in another machine. The subsystems communicate through the network to provide the required functionality.
Dockerize all monoliths/microservices, databases, caches and the frontend.

6.3 Ultimo Five Machines per Team

Each team uses at least five distinct machines. Machines 1–3 are dedicated to that team; Machines 4 and 5 may be shared. If both teams use this allocation and share Machines 4 and 5, the squad uses at least eight distinct machines: four backend, two frontend, one shared infrastructure, and one shared PMS machine.

ID

Requirement

DEP-U01

Deploy each team's microservice system on at least five distinct machines using the allocation below.

DEP-U02

Use Machines 1 and 2 for the team's backend microservices. Their databases and/or caches may optionally be hosted on those backend machines.

DEP-U03

Use Machine 3 for the team's frontend, separately from its backend machines.

DEP-U04

Use Machine 4 for Kafka, the API Gateway, and Service Discovery together. The two teams may share this machine.

DEP-U05

Use Machine 5 for the Property Management System and, where applicable, its supporting database and/or cache. The two teams and partner squad(s) must share this machine.

DEP-U06 (bonus)

Use Kubernetes to orchestrate communication among the frontend, microservices, infrastructure, and Kafka message broker.

Page 13


7. System Integration
The host subsystem is the assessed team's subsystem; the partner is the other team's subsystem in the same squad. Respect each subsystem's authoritative data and service ownership.
Partner contracts must agree on supplied data, operations, messages, outcomes, and responsibility boundaries. Document unspecified implementation details in the API contract. Apply the transport prescribed by the selected integration level and any explicit feature-specific Kafka requirement.
Actual-partner REST replaces the permission to demonstrate against mocks when Medium integration is selected. Ultimo service integration uses Kafka request/response rather than requiring duplicate REST implementations of the same interaction.

7.1 Simplex Standalone Mock Integration

ID INT-S01
INT-S02

Requirement
Provide backend APIs needed to enable the partner subsystem's functionality, as specified by the functional requirements.
The host may consume services from standalone mock backend or infrastructure applications simulating the partner backend and its service responses.

7.2 Medium Authorized Partner REST APIs

ID INT-M01 INT-M02 INT-M03

Requirement
Request and consume the actual partner subsystem's data through REST APIs.
Provide the actual partner with the data and services required by the functional specification.
Authenticate and authorize access to partner-integration APIs. Allow only the trusted partner subsystem and reject requests from untrusted systems.

7.3 Ultimo Kafka Request and Response

ID INT-U01 INT-U02 INT-U03

Requirement
Provide services to and consume services from the actual partner subsystem through Kafka, according to the functional requirements.
Give every Kafka service request a send channel and a receive channel. Associate every received response with the request that originated it.
If a Kafka service request fails, the requesting host must resend it through Kafka.

Page 14


8. Penalty
P1) NOT using GitHub frequently during the project to manage different deliverable versions and project management results in up to 10 points penalty of your assessment grade. P2) In your Contribution Declaration Sheet, submit the proof of GitHub contribution. You will need to set your repository to public to collect the contribution data. State the name of every member if the GitHub username does not contain your first name AND last name. Only publish your repository at most 24 hours before submission. Missing the GitHub contribution results in 3 points penalty. P3) NOT submitting the zip file of your squad's final deliverable on GitHub results in 3 points penalty. P4) NOT submitting the Project Charter before Milestone 1 results in 2 points penalty.
Page 15
