package org.jenkinsci.plugins.pipeline.github.client;

import java.io.Serializable;
import java.util.List;

import org.eclipse.egit.github.core.Team;
import org.eclipse.egit.github.core.User;

/**
 * Response of {@code GET /repos/{owner}/{repo}/pulls/{pull_number}/requested_reviewers}.
 * GitHub returns an object with {@code users} and {@code teams} arrays, not a bare array.
 */
public class RequestedReviewers implements Serializable {
    private static final long serialVersionUID = 1L;

    private List<User> users;
    private List<Team> teams;

    public List<User> getUsers() {
        return users;
    }

    public void setUsers(final List<User> users) {
        this.users = users;
    }

    public List<Team> getTeams() {
        return teams;
    }

    public void setTeams(final List<Team> teams) {
        this.teams = teams;
    }
}
