package org.jenkinsci.plugins.pipeline.github;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.jenkinsci.plugins.github_branch_source.GitHubSCMSource;
import org.jenkinsci.plugins.github_branch_source.PullRequestSCMHead;
import org.jenkinsci.plugins.workflow.job.WorkflowJob;
import org.junit.Rule;
import org.junit.Test;
import org.jvnet.hudson.test.JenkinsRule;

import com.github.tomakehurst.wiremock.junit.WireMockRule;

import hudson.model.Item;
import jenkins.scm.api.SCMHead;
import jenkins.scm.api.SCMSource;

/**
 * @author Aaron Whiteside
 */
public class PullRequestGroovyObjectTest {

    @Rule
    public JenkinsRule r = new JenkinsRule();

    @Rule
    public WireMockRule wireMockRule = new WireMockRule();

    public static class TestHeadByItemImpl extends SCMHead.HeadByItem {
        @Override
        public SCMHead getHead(Item item) {
            return new PullRequestSCMHead("PR-42", "owner", "repo", null, 42, null, null, null);
        }
    }

    public static class TestSourceByItemImpl extends SCMSource.SourceByItem {
        public TestSourceByItemImpl(int port) {
            this.port = port;
        }

        @Override
        public SCMSource getSource(Item item) {
            GitHubSCMSource result = new GitHubSCMSource("owner", "repo", null, false);
            result.setCredentialsId("credentialsId");
            result.setApiUri(String.format("http://localhost:%d", port));
            return result;
        }

        private int port;
    }

    @Test
    public void testReadOnlyProperties() throws Exception {
        WorkflowJob job = r.createProject(WorkflowJob.class, "p");
        r.getInstance().getAllItems().forEach(System.out::println);
    }

    @Test
    public void testPullRequestBaseSha() throws Exception {
        WorkflowJob job = r.createProject(WorkflowJob.class, "p");
        r.jenkins.getExtensionList(SCMHead.HeadByItem.class).add(new TestHeadByItemImpl());
        r.jenkins.getExtensionList(SCMSource.SourceByItem.class).add(new TestSourceByItemImpl(wireMockRule.port()));
        stubFor(get(urlPathMatching("/api/v3/repos/owner/repo/pulls/42"))
            .willReturn(aResponse()
                .withStatus(200)
                .withBody("{\"base\":{\"sha\":\"abc\"}}")));
        PullRequestGroovyObject prgo = new PullRequestGroovyObject((WorkflowJob)job);
        assertEquals("abc", prgo.getBaseSha());
   }

    private PullRequestGroovyObject newPullRequestGroovyObject() throws Exception {
        WorkflowJob job = r.createProject(WorkflowJob.class, "p");
        r.jenkins.getExtensionList(SCMHead.HeadByItem.class).add(new TestHeadByItemImpl());
        r.jenkins.getExtensionList(SCMSource.SourceByItem.class).add(new TestSourceByItemImpl(wireMockRule.port()));
        stubFor(get(urlPathMatching("/api/v3/repos/owner/repo/pulls/42"))
            .willReturn(aResponse()
                .withStatus(200)
                .withBody("{\"number\":42,\"base\":{\"sha\":\"abc\"}}")));
        return new PullRequestGroovyObject(job);
    }

    private static <T> List<T> toList(final Iterable<T> iterable) {
        List<T> list = new ArrayList<>();
        for (T item : iterable) {
            list.add(item);
        }
        return list;
    }

    @Test
    public void testRequestedReviewers() throws Exception {
        // GitHub returns an object {"users":[...],"teams":[...]}, not a bare array.
        stubFor(get(urlPathMatching("/api/v3/repos/owner/repo/pulls/42/requested_reviewers"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"users\":[{\"login\":\"octocat\"},{\"login\":\"hubot\"}],"
                        + "\"teams\":[{\"name\":\"justice-league\"},{\"name\":\"avengers\"}]}")));
        PullRequestGroovyObject prgo = newPullRequestGroovyObject();
        assertEquals(List.of("octocat", "hubot"), toList(prgo.getRequestedReviewers()));
        assertEquals(List.of("justice-league", "avengers"), toList(prgo.getRequestedTeamReviewers()));
    }

    @Test
    public void testDeleteReviewRequests() throws Exception {
        // GitHub answers DELETE requested_reviewers with 200 and the pull request body, not 204.
        stubFor(delete(urlPathMatching("/api/v3/repos/owner/repo/pulls/42/requested_reviewers"))
            .withRequestBody(containing("octocat"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"number\":42}")));
        PullRequestGroovyObject prgo = newPullRequestGroovyObject();
        prgo.deleteReviewRequests(List.of("octocat"));
    }

    @Test
    public void testReviews() throws Exception {
        stubFor(get(urlPathMatching("/api/v3/repos/owner/repo/pulls/42/reviews"))
            .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("[{\"id\":1,\"user\":{\"login\":\"octocat\"},\"body\":\"looks good\","
                        + "\"state\":\"APPROVED\",\"commit_id\":\"abc123\"}]")));
        PullRequestGroovyObject prgo = newPullRequestGroovyObject();
        List<ReviewGroovyObject> reviews = toList(prgo.getReviews());
        assertEquals(1, reviews.size());
        assertEquals(1L, reviews.get(0).getId());
        assertEquals("octocat", reviews.get(0).getUser());
        assertEquals("looks good", reviews.get(0).getBody());
        assertEquals("APPROVED", reviews.get(0).getState());
        assertEquals("abc123", reviews.get(0).getCommitId());
    }
}