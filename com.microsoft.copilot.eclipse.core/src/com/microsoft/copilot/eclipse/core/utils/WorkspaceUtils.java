// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.utils;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.IPath;
import org.eclipse.lsp4j.WorkspaceFolder;

/**
 * Utils for workspace-related operations.
 */
public class WorkspaceUtils {

  /**
   * List all top-level workspace projects in the current workspace.
   *
   * @return list of top-level workspace projects
   */
  public static List<IProject> listTopLevelProjects() {
    IProject[] projects = ResourcesPlugin.getWorkspace().getRoot().getProjects();

    List<IProject> accessibleProjects = new ArrayList<>();

    // Collect accessible projects
    for (IProject project : projects) {
      if (project.isAccessible()) {
        accessibleProjects.add(project);
      }
    }

    // Filter to only keep parent projects (not nested within another project)
    List<IProject> topLevelProjects = new ArrayList<>();
    for (IProject project : accessibleProjects) {
      URI uri = project.getLocationURI();
      if (uri == null) {
        continue;
      }

      boolean isTopLevel = true;
      String uriPath = uri.toString();

      for (IProject otherProject : accessibleProjects) {
        if (project.equals(otherProject)) {
          continue;
        }

        URI otherUri = otherProject.getLocationURI();
        if (otherUri == null) {
          continue;
        }

        String otherPath = otherUri.toString();
        // Check if this project is nested within another project
        if (uriPath.startsWith(otherPath + "/")) {
          isTopLevel = false;
          break;
        }
      }

      if (isTopLevel) {
        topLevelProjects.add(project);
      }
    }

    return topLevelProjects;
  }

  /**
   * List all top level projects that are git repositories.
   *
   * @return list of top-level projects that are git repositories
   */
  public static List<IProject> listTopLevelProjectsWithGitRepository() {
    return listTopLevelProjects().stream().filter(WorkspaceUtils::isGitRepository).toList();
  }

  /**
   * List all top level projects as workspace folders in the current workspace.
   */
  public static List<WorkspaceFolder> listWorkspaceFolders() {
    List<IProject> projects = WorkspaceUtils.listTopLevelProjects();

    List<WorkspaceFolder> folders = new ArrayList<>();
    for (IProject project : projects) {
      URI uri = FileUtils.getResourceAsUri(project);
      if (uri != null) {
        WorkspaceFolder folder = new WorkspaceFolder();
        folder.setUri(uri.toASCIIString());
        folder.setName(project.getName());
        folders.add(folder);
      }
    }
    return folders;
  }

  /**
   * Check if a project is the root of a git repository, a linked worktree or a submodule.
   *
   * @param project the project to check
   * @return true if the project contains a .git folder or a .git file pointing to one, false otherwise
   */
  public static boolean isGitRepository(IProject project) {
    if (project == null || !project.isAccessible()) {
      return false;
    }

    // Use java.io.File API to check for .git folder directly in the file system
    // This works even when .git is excluded in the .project file
    IPath location = project.getLocation();
    if (location == null) {
      return false;
    }

    File git = new File(location.toFile(), ".git");
    if (git.isDirectory()) {
      return true;
    }
    // Linked worktrees and submodules have a .git file containing "gitdir: <path>"
    if (!git.isFile()) {
      return false;
    }
    try (BufferedReader reader = Files.newBufferedReader(git.toPath(), StandardCharsets.UTF_8)) {
      String firstLine = reader.readLine();
      return firstLine != null && firstLine.startsWith("gitdir:");
    } catch (IOException e) {
      return false;
    }
  }

}
