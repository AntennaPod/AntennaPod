package de.danoeh.antennapod.net.discovery;

import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.core.SingleOnSubscribe;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

public class CombinedSearcher implements PodcastSearcher {
    private static final String TAG = "CombinedSearcher";
    /** What the searchers put as the author when a result has none. */
    private static final String UNKNOWN_AUTHOR = "Unknown";

    public CombinedSearcher() {
    }

    public Single<List<PodcastSearchResult>> search(String query) {
        ArrayList<Disposable> disposables = new ArrayList<>();
        List<List<PodcastSearchResult>> singleResults = new ArrayList<>(
                Collections.nCopies(PodcastSearcherRegistry.getSearchProviders().size(), null));
        CountDownLatch latch = new CountDownLatch(PodcastSearcherRegistry.getSearchProviders().size());
        for (int i = 0; i < PodcastSearcherRegistry.getSearchProviders().size(); i++) {
            PodcastSearcherRegistry.SearcherInfo searchProviderInfo
                    = PodcastSearcherRegistry.getSearchProviders().get(i);
            PodcastSearcher searcher = searchProviderInfo.searcher;
            if (searchProviderInfo.weight <= 0.00001f || searcher.getClass() == CombinedSearcher.class) {
                latch.countDown();
                continue;
            }
            final int index = i;
            disposables.add(searcher.search(query).subscribe(e -> {
                        singleResults.set(index, e);
                        latch.countDown();
                    }, throwable -> {
                        Log.d(TAG, Log.getStackTraceString(throwable));
                        latch.countDown();
                    }
            ));
        }

        return Single.create((SingleOnSubscribe<List<PodcastSearchResult>>) subscriber -> {
            latch.await();
            List<PodcastSearchResult> results = weightSearchResults(singleResults);
            subscriber.onSuccess(results);
        })
                .doOnDispose(() -> {
                    for (Disposable disposable : disposables) {
                        if (disposable != null) {
                            disposable.dispose();
                        }
                    }
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    private List<PodcastSearchResult> weightSearchResults(List<List<PodcastSearchResult>> singleResults) {
        return weightSearchResults(singleResults, PodcastSearcherRegistry.getSearchProviders());
    }

    /**
     * Ranks the results of all providers together. Results from different providers with the same title and
     * author are the same podcast, so they are listed once, keeping the iTunes entry: Apple's data is maintained
     * by the publishers.
     */
    @VisibleForTesting
    static List<PodcastSearchResult> weightSearchResults(List<List<PodcastSearchResult>> singleResults,
                                                         List<PodcastSearcherRegistry.SearcherInfo> providers) {
        HashMap<String, Float> resultRanking = new HashMap<>();
        HashMap<String, PodcastSearchResult> urlToResult = new HashMap<>();
        HashMap<String, String> nameToUrl = new HashMap<>();
        HashMap<String, Integer> nameToProvider = new HashMap<>();
        for (int i = 0; i < singleResults.size(); i++) {
            float providerPriority = providers.get(i).weight;
            boolean isItunes = providers.get(i).searcher instanceof ItunesPodcastSearcher;
            List<PodcastSearchResult> providerResults = singleResults.get(i);
            if (providerResults == null) {
                continue;
            }
            for (int position = 0; position < providerResults.size(); position++) {
                PodcastSearchResult result = providerResults.get(position);
                String url = result.feedUrl;
                String name = nameOf(result);
                Integer nameProvider = name == null ? null : nameToProvider.get(name);
                if (nameProvider != null && nameProvider != i) {
                    url = nameToUrl.get(name);
                    if (isItunes) {
                        urlToResult.put(url, result);
                    }
                } else {
                    urlToResult.put(url, result);
                    if (name != null && nameProvider == null) {
                        nameToUrl.put(name, url);
                        nameToProvider.put(name, i);
                    }
                }

                float ranking = 0;
                if (resultRanking.containsKey(url)) {
                    ranking = resultRanking.get(url);
                }
                ranking += 1.f / (position + 1.f);
                resultRanking.put(url, ranking * providerPriority);
            }
        }
        List<Map.Entry<String, Float>> sortedResults = new ArrayList<>(resultRanking.entrySet());
        Collections.sort(sortedResults, (o1, o2) -> Double.compare(o2.getValue(), o1.getValue()));

        List<PodcastSearchResult> results = new ArrayList<>();
        for (Map.Entry<String, Float> res : sortedResults) {
            results.add(urlToResult.get(res.getKey()));
        }
        return results;
    }

    /**
     * Returns the title and author of a result, to find the same podcast from different providers,
     * or null if it has no title or author.
     */
    @Nullable
    private static String nameOf(PodcastSearchResult result) {
        if (result.title == null || result.author == null) {
            return null;
        }
        String title = result.title.trim();
        String author = result.author.trim();
        if (title.isEmpty() || author.isEmpty() || author.equals(UNKNOWN_AUTHOR)) {
            return null;
        }
        return title.toLowerCase(Locale.ROOT) + "\n" + author.toLowerCase(Locale.ROOT);
    }

    @Override
    public Single<String> lookupUrl(String url) {
        return PodcastSearcherRegistry.lookupUrl(url);
    }

    @Override
    public boolean urlNeedsLookup(String url) {
        return PodcastSearcherRegistry.urlNeedsLookup(url);
    }

    @Override
    public String getName() {
        ArrayList<String> names = new ArrayList<>();
        for (int i = 0; i < PodcastSearcherRegistry.getSearchProviders().size(); i++) {
            PodcastSearcherRegistry.SearcherInfo searchProviderInfo
                    = PodcastSearcherRegistry.getSearchProviders().get(i);
            PodcastSearcher searcher = searchProviderInfo.searcher;
            if (searchProviderInfo.weight > 0.00001f && searcher.getClass() != CombinedSearcher.class) {
                names.add(searcher.getName());
            }
        }
        return TextUtils.join(", ", names);
    }
}
