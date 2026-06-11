package com.nextgen.demo.gateway.controller;

import com.nextgen.demo.gateway.model.AdvanceApplicationRequest;
import com.nextgen.demo.gateway.model.HumanActionRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/gateway")
public class AdvanceWorkflowController {

    private final RestClient conductorClient;
    private final RestClient reimbursementClient;

    public AdvanceWorkflowController(
            @Qualifier("conductorClient") RestClient conductorClient,
            @Qualifier("reimbursementClient") RestClient reimbursementClient) {
        this.conductorClient = conductorClient;
        this.reimbursementClient = reimbursementClient;
    }

    @PostMapping("/conductor/register")
    public Map<String, Object> registerMetadata() throws IOException {
        String taskDefs = readResource("conductor/task-defs.json");
        String workflow = readResource("conductor/advance-application-workflow.json");
        String compensationWorkflow = readResource("conductor/advance-application-compensation-workflow.json");
        String workflows = "[" + workflow + "," + compensationWorkflow + "]";

        conductorClient.post().uri("/metadata/taskdefs").contentType(MediaType.APPLICATION_JSON).body(taskDefs).retrieve().toBodilessEntity();
        conductorClient.put().uri("/metadata/workflow").contentType(MediaType.APPLICATION_JSON).body(workflows).retrieve().toBodilessEntity();

        return Map.of(
                "registered", true,
                "workflow", "advance_application_workflow",
                "compensationWorkflow", "advance_application_compensation"
        );
    }

    @PostMapping("/advance/applications")
    public Map<String, Object> submitAdvanceApplication(@Valid @RequestBody AdvanceApplicationRequest request) {
        Map<String, Object> application = reimbursementClient.post()
                .uri("/advance/applications")
                .body(request)
                .retrieve()
                .body(Map.class);

        String applicationId = String.valueOf(application.get("applicationId"));
        Map<String, Object> startRequest = Map.of(
                "name", "advance_application_workflow",
                "version", 1,
                "correlationId", applicationId,
                "input", Map.of(
                        "applicationId", applicationId,
                        "employeeId", request.employeeId(),
                        "amount", request.amount(),
                        "reason", request.reason()
                )
        );
        String workflowId = conductorClient.post()
                .uri("/workflow")
                .body(startRequest)
                .retrieve()
                .body(String.class);

        return Map.of(
                "application", application,
                "workflowId", workflowId,
                "nextStep", "Complete wait_level_1_recommendation from Postman after checking workflow status"
        );
    }

    @GetMapping("/workflows/{workflowId}")
    public Map<String, Object> workflow(@PathVariable String workflowId) {
        return conductorClient.get()
                .uri("/workflow/{workflowId}?includeTasks=true", workflowId)
                .retrieve()
                .body(Map.class);
    }

    @PostMapping("/workflows/{workflowId}/human-actions/{referenceTaskName}")
    public Map<String, Object> completeHumanTask(
            @PathVariable String workflowId,
            @PathVariable String referenceTaskName,
            @Valid @RequestBody HumanActionRequest request) {
        Map<String, Object> workflow = workflow(workflowId);
        Map<String, Object> task = findHumanTask(workflow, referenceTaskName);

        conductorClient.post()
                .uri("/tasks")
                .body(Map.of(
                        "workflowInstanceId", workflowId,
                        "taskId", task.get("taskId"),
                        "status", "COMPLETED",
                        "outputData", Map.of(
                                "actionByEmployeeId", request.actionByEmployeeId(),
                                "action", request.action().toUpperCase(),
                                "remarks", request.remarks() == null ? "" : request.remarks()
                        )
                ))
                .retrieve()
                .toBodilessEntity();

        return Map.of(
                "completed", true,
                "workflowId", workflowId,
                "referenceTaskName", referenceTaskName,
                "taskId", task.get("taskId")
        );
    }

    @GetMapping("/advance/applications/{applicationId}")
    public Map<String, Object> application(@PathVariable String applicationId) {
        return reimbursementClient.get()
                .uri("/advance/applications/{applicationId}", applicationId)
                .retrieve()
                .body(Map.class);
    }

    @GetMapping("/advance/applications/{applicationId}/history")
    public List<Map<String, Object>> history(@PathVariable String applicationId) {
        return reimbursementClient.get()
                .uri("/advance/applications/{applicationId}/history", applicationId)
                .retrieve()
                .body(List.class);
    }

    private Map<String, Object> findHumanTask(Map<String, Object> workflow, String referenceTaskName) {
        List<Map<String, Object>> tasks = (List<Map<String, Object>>) workflow.getOrDefault("tasks", List.of());
        return tasks.stream()
                .filter(task -> referenceTaskName.equals(task.get("referenceTaskName")))
                .filter(task -> List.of("SCHEDULED", "IN_PROGRESS").contains(String.valueOf(task.get("status"))))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No open human task found for referenceTaskName: " + referenceTaskName
                ));
    }

    private String readResource(String path) throws IOException {
        return StreamUtils.copyToString(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8);
    }
}
