package com.example.ui.screens

import android.content.ClipDescription
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.R
import com.example.data.local.ProjectEntity
import com.example.domain.model.StudioToolId
import com.example.domain.model.StudioToolSpec
import com.example.domain.model.ToolCategory
import com.example.ui.components.ExpressiveLargeTopAppBar
import com.example.ui.components.OfflinePrivacyBadge
import com.example.ui.components.categoryAccentColor
import com.example.ui.components.toolIconFor
import androidx.core.net.toUri
import com.example.ui.viewmodel.HomeAndLibraryViewModel
import kotlinx.coroutines.launch
import java.io.File

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalSharedTransitionApi::class,
    ExperimentalFoundationApi::class,
    ExperimentalLayoutApi::class
)
@Composable
fun HomeScreen(
    viewModel: HomeAndLibraryViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenEditor: (Uri, Long, Int) -> Unit,
    onOpenCamera: () -> Unit,
    onOpenTool: (StudioToolSpec) -> Unit,
    onOpenBatchTool: (List<Uri>, StudioToolId) -> Unit,
    onSeeAllProjects: () -> Unit
) {
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val recentProjects by viewModel.recentProjects.collectAsStateWithLifecycle()
    val filteredTools by viewModel.filteredTools.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val searchBarState = rememberSearchBarState()
    var isDragHovering by remember { mutableStateOf(false) }

    val singlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val persisted = viewModel.persistImportedUri(uri) ?: uri
                onOpenEditor(persisted, -1L, 0)
            }
        }
    }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.size == 1) {
            scope.launch {
                val persisted = viewModel.persistImportedUri(uris.first()) ?: uris.first()
                onOpenEditor(persisted, -1L, 0)
            }
        } else if (uris.size > 1) {
            onOpenBatchTool(uris, StudioToolId.FORMAT_CONVERTER)
        }
    }

    val dropTarget = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                isDragHovering = true
            }

            override fun onExited(event: DragAndDropEvent) {
                isDragHovering = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isDragHovering = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isDragHovering = false
                val clip = event.toAndroidDragEvent().clipData ?: return false
                if (clip.itemCount > 0) {
                    val uri = clip.getItemAt(0).uri
                    if (uri != null) {
                        scope.launch {
                            val persisted = viewModel.persistImportedUri(uri) ?: uri
                            onOpenEditor(persisted, -1L, 0)
                        }
                        return true
                    }
                }
                return false
            }
        }
    }

    val searchInputField = @Composable {
        SearchBarDefaults.InputField(
            query = searchQuery,
            onQueryChange = viewModel::setSearchQuery,
            onSearch = { scope.launch { searchBarState.animateToCollapsed() } },
            expanded = searchBarState.currentValue == androidx.compose.material3.SearchBarValue.Expanded,
            onExpandedChange = { expand ->
                scope.launch {
                    if (expand) searchBarState.animateToExpanded()
                    else searchBarState.animateToCollapsed()
                }
            },
            placeholder = { Text(stringResource(R.string.home_search_hint)) },
            leadingIcon = {
                if (searchBarState.currentValue == androidx.compose.material3.SearchBarValue.Expanded) {
                    IconButton(onClick = { scope.launch { searchBarState.animateToCollapsed() } }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                } else {
                    Icon(Icons.Rounded.Search, contentDescription = "Search tools")
                }
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                    }
                }
            },
            modifier = Modifier.testTag("home_search_input")
        )
    }

    ExpandedFullScreenSearchBar(
        state = searchBarState,
        inputField = searchInputField
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredTools, key = { it.id.name }) { tool ->
                ToolSearchRow(
                    tool = tool,
                    onClick = {
                        scope.launch { searchBarState.animateToCollapsed() }
                        onOpenTool(tool)
                    }
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    event.mimeTypes().any { it.startsWith("image/") || it == ClipDescription.MIMETYPE_TEXT_URILIST }
                },
                target = dropTarget
            ),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ExpressiveLargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                subtitle = {
                    Text(
                        text = stringResource(R.string.app_tagline),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    OfflinePrivacyBadge(modifier = Modifier.padding(end = 12.dp))
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Search Bar
            item(key = "search_bar") {
                SearchBar(
                    state = searchBarState,
                    inputField = searchInputField,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_bar")
                )
            }

            // Hero Quick-Import Studio Card
            item(key = "quick_import") {
                QuickImportCard(
                    isDragHovering = isDragHovering,
                    onPickGallery = {
                        singlePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onPickMultiple = {
                        multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onOpenCamera = onOpenCamera,
                    onImportClipboard = {
                        scope.launch {
                            val clipUri = viewModel.importClipboardUri()
                            if (clipUri != null) {
                                val persisted = viewModel.persistImportedUri(clipUri) ?: clipUri
                                onOpenEditor(persisted, -1L, 0)
                            } else {
                                snackbarHostState.showSnackbar("No image found in clipboard.")
                            }
                        }
                    }
                )
            }

            // Recent Projects Carousel
            item(key = "recent_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.recent_projects),
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (recentProjects.isNotEmpty()) {
                        TextButton(onClick = onSeeAllProjects) {
                            Text(stringResource(R.string.see_all))
                        }
                    }
                }
            }

            item(key = "recent_carousel") {
                if (recentProjects.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = stringResource(R.string.no_recent_projects),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    val carouselState = rememberCarouselState { recentProjects.size }
                    HorizontalMultiBrowseCarousel(
                        state = carouselState,
                        preferredItemWidth = 176.dp,
                        itemSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) { index ->
                        val project = recentProjects[index]
                        RecentProjectCarouselItem(
                            project = project,
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            onClick = { onOpenEditor(project.sourceUri.toUri(), project.id, 0) },
                            modifier = Modifier.maskClip(MaterialTheme.shapes.large)
                        )
                    }
                }
            }

            // Category Filter Chips
            item(key = "category_chips") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "all") {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { viewModel.selectCategory(null) },
                            label = { Text("All (${filteredTools.size})") },
                            modifier = Modifier.testTag("cat_chip_all")
                        )
                    }
                    items(ToolCategory.entries, key = { it.name }) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                viewModel.selectCategory(if (selectedCategory == cat) null else cat)
                            },
                            label = { Text(cat.title) },
                            modifier = Modifier.testTag("cat_chip_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            // Tool Grid Sections grouped by Category
            val grouped = filteredTools.groupBy { it.category }
            grouped.forEach { (category, tools) ->
                item(key = "cat_header_${category.name}") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(categoryAccentColor(category))
                        )
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }

                val rows = tools.chunked(2)
                items(rows, key = { pair -> pair.joinToString("_") { it.id.name } }) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { tool ->
                            ToolCard(
                                tool = tool,
                                onClick = { onOpenTool(tool) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickImportCard(
    isDragHovering: Boolean,
    onPickGallery: () -> Unit,
    onPickMultiple: () -> Unit,
    onOpenCamera: () -> Unit,
    onImportClipboard: () -> Unit
) {
    val borderColor = if (isDragHovering) MaterialTheme.colorScheme.secondary else Color.Transparent
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, borderColor, MaterialTheme.shapes.extraLarge)
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Start a New Project",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.import_drop_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onPickGallery,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("quick_import_gallery_fab")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = stringResource(R.string.import_gallery))
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = onPickGallery,
                        label = { Text(stringResource(R.string.import_gallery)) },
                        leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("import_gallery_chip")
                    )
                    AssistChip(
                        onClick = onOpenCamera,
                        label = { Text(stringResource(R.string.import_camera)) },
                        leadingIcon = { Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("import_camera_chip")
                    )
                    AssistChip(
                        onClick = onPickMultiple,
                        label = { Text(stringResource(R.string.import_multi)) },
                        leadingIcon = { Icon(Icons.Rounded.Collections, null, Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("import_multi_chip")
                    )
                    AssistChip(
                        onClick = onImportClipboard,
                        label = { Text(stringResource(R.string.import_clipboard)) },
                        leadingIcon = { Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("import_clipboard_chip")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun RecentProjectCarouselItem(
    project: ProjectEntity,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.surfaceContainerHigh
    with(sharedTransitionScope) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(accent)
                .clickable(onClick = onClick)
                .sharedElement(
                    sharedContentState = rememberSharedContentState(key = "project_${project.id}"),
                    animatedVisibilityScope = animatedVisibilityScope
                )
        ) {
            val model = project.thumbnailPath?.let { File(it) } ?: project.sourceUri.toUri()
            AsyncImage(
                model = model,
                contentDescription = project.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(12.dp)
            ) {
                Column {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.width}×${project.height}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolCard(
    tool: StudioToolSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = categoryAccentColor(tool.category)
    Card(
        onClick = onClick,
        modifier = modifier.testTag("tool_card_${tool.id.name.lowercase()}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.16f),
                contentColor = accent,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = toolIconFor(tool.id),
                        contentDescription = tool.name,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tool.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ToolSearchRow(
    tool: StudioToolSpec,
    onClick: () -> Unit
) {
    val accent = categoryAccentColor(tool.category)
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.15f),
                contentColor = accent,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(toolIconFor(tool.id), contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(tool.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = tool.category.title,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
    }
}
