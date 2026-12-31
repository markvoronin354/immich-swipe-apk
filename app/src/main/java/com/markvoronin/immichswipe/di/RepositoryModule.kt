package com.markvoronin.immichswipe.di

import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.data.local.dao.AlbumAssetDao
import com.markvoronin.immichswipe.data.repository.AlbumRepository
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.OtherOwners
import com.markvoronin.immichswipe.data.repository.PeopleRepository
import com.markvoronin.immichswipe.data.repository.SavedOtherOwners
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Only the repositories whose constructors have optional test parameters are provided by hand.
 * Everything else (session, account, auth, user, swipe decision) is created through its own
 * @Inject constructor.
 */
@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideAlbumRepository(sessionManager: SessionManager, otherOwners: OtherOwners): AlbumRepository {
        return AlbumRepository(sessionManager = sessionManager, otherOwners = otherOwners)
    }

    @Provides
    fun provideOtherOwners(savedOtherOwners: SavedOtherOwners): OtherOwners = savedOtherOwners

    @Provides
    @Singleton
    fun providePeopleRepository(sessionManager: SessionManager): PeopleRepository {
        return PeopleRepository(sessionManager = sessionManager)
    }

    @Provides
    @Singleton
    fun provideAssetRepository(
        sessionManager: SessionManager,
        albumAssetDao: AlbumAssetDao,
        otherOwners: OtherOwners
    ): AssetRepository {
        return AssetRepository(sessionManager = sessionManager, albumAssetDao = albumAssetDao, otherOwners = otherOwners)
    }
}
