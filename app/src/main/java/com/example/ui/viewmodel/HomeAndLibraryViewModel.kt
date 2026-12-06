package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BatchJobEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectRepository
import com.example.domain.model.ToolCatalog
import com.example.domain.model.ToolCategory
import com.example.engine.ImageIoEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeAndLibraryViewModel @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val imageIoEngine: ImageIoEngine
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ToolCategory?>(null)
    val selectedCategory: StateFlow<ToolCategory?> = _selectedCategory.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    val recentProjects: StateFlow<List<ProjectEntity>> = projectRepository.recentProjects.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val projects: StateFlow<List<ProjectEntity>> = combine(
        projectRepository.allProjects,
        _favoritesOnly,
        _searchQuery
    ) { list, favOnly, query ->
        list.filter { item ->
            (!favOnly || item.isFavorite) &&
                (query.isBlank() || item.title.contains(query, ignoreCase = true))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val batchJobs: StateFlow<List<BatchJobEntity>> = projectRepository.batchJobs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val filteredTools = combine(_searchQuery, _selectedCategory) { q, cat ->
        ToolCatalog.allTools.filter { tool ->
            (cat == null || tool.category == cat) &&
                (q.isBlank() ||
                    tool.name.contains(q, ignoreCase = true) ||
                    tool.subtitle.contains(q, ignoreCase = true) ||
                    tool.keywords.contains(q, ignoreCase = true))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ToolCatalog.allTools)

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: ToolCategory?) {
        _selectedCategory.value = category
    }

    fun setFavoritesOnly(favOnly: Boolean) {
        _favoritesOnly.value = favOnly
    }

    fun toggleFavorite(project: ProjectEntity) {
        viewModelScope.launch {
            projectRepository.toggleFavorite(project.id, !project.isFavorite)
        }
    }

    fun deleteProject(projectId: Long) {
        viewModelScope.launch {
            projectRepository.deleteProject(projectId)
        }
    }

    fun clearFinishedBatchJobs() {
        viewModelScope.launch {
            projectRepository.clearFinishedBatchJobs()
        }
    }

    fun deleteBatchJob(id: String) {
        viewModelScope.launch {
            projectRepository.deleteBatchJob(id)
        }
    }

    suspend fun importClipboardUri(): Uri? = imageIoEngine.readClipboardImageUri()

    suspend fun persistImportedUri(uri: Uri): Uri? = imageIoEngine.copyUriToAppWorkspace(uri) ?: uri
}
