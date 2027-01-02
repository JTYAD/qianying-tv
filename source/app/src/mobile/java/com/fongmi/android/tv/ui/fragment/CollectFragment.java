package com.fongmi.android.tv.ui.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.MenuProvider;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Collect;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.FragmentCollectBinding;
import com.fongmi.android.tv.model.SiteViewModel;
import com.fongmi.android.tv.ui.activity.FolderActivity;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.ui.activity.WebActivity;
import com.fongmi.android.tv.ui.adapter.CollectAdapter;
import com.fongmi.android.tv.ui.adapter.SearchAdapter;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.custom.CustomScroller;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class CollectFragment extends BaseFragment implements MenuProvider, CollectAdapter.OnClickListener, SearchAdapter.OnClickListener, CustomScroller.Callback {

    private FragmentCollectBinding mBinding;
    private CollectAdapter mCollectAdapter;
    private SearchAdapter mSearchAdapter;
    private CustomScroller mScroller;
    private SiteViewModel mViewModel;
    private List<Site> mSites;
    /** 2.5.1（TASK-09）：本轮搜索里有结果的站点 key；没结果的站（空/失败/超时）搜索收尾后从站点条里去掉。 */
    private final Set<String> mHasResultKeys = new HashSet<>();
    private Runnable mSiteBarRefresh;

    public static CollectFragment newInstance(String keyword) {
        Bundle args = new Bundle();
        args.putString("keyword", keyword);
        CollectFragment fragment = new CollectFragment();
        fragment.setArguments(args);
        return fragment;
    }

    private String getKeyword() {
        return getArguments().getString("keyword");
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentCollectBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void initMenu() {
        if (isHidden()) return;
        AppCompatActivity activity = (AppCompatActivity) requireActivity();
        activity.setSupportActionBar(mBinding.toolbar);
        activity.getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        activity.addMenuProvider(this, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
        activity.setTitle(getKeyword());
    }

    @Override
    protected void initView() {
        mScroller = new CustomScroller(this);
        setRecyclerView();
        setViewModel();
        setSites();
        setWidth();
        search();
    }

    @Override
    protected void initEvent() {
        mBinding.toolbar.setOnClickListener(this::onEdit);
    }

    private void onEdit(View view) {
        Bundle result = new Bundle();
        result.putBoolean("edit", true);
        getParentFragmentManager().setFragmentResult("result", result);
        getParentFragmentManager().popBackStack();
    }

    private void setRecyclerView() {
        mBinding.collect.setItemAnimator(null);
        mBinding.collect.setHasFixedSize(true);
        mBinding.collect.setAdapter(mCollectAdapter = new CollectAdapter(this));
        mBinding.recycler.setHasFixedSize(true);
        mBinding.recycler.addOnScrollListener(mScroller);
        mBinding.recycler.setAdapter(mSearchAdapter = new SearchAdapter(this));
        ((GridLayoutManager) (mBinding.recycler.getLayoutManager())).setSpanCount(getCount());
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(SiteViewModel.class).init();
        mViewModel.getSearch().observe(this, this::setCollect);
        mViewModel.getResult().observe(this, this::setSearch);
        // 2.5.1（TASK-09）：站点一个个完成后，150ms 合并一次刷新站点条（去掉空站点的页签）
        mViewModel.getFinishedSites().observe(getViewLifecycleOwner(), finished -> {
            mSiteBarRefresh = () -> refreshSiteBar(mViewModel.getFinishedSites().getValue());
            App.post(mSiteBarRefresh, 150);
        });
        mViewModel.getAction().observe(getViewLifecycleOwner(), result -> WebActivity.handleAction(requireActivity(), result));
    }

    private void setSites() {
        // PY 接口站点排到最后（其它站点保持配置顺序）
        mSites = com.fongmi.android.tv.utils.SearchSites.searchable();
    }

    private void setWidth() {
        int width = 0;
        int space = ResUtil.dp2px(48);
        int maxWidth = ResUtil.getScreenWidth() / (getCount() + 1) - ResUtil.dp2px(40);
        for (Site site : mSites) width = Math.max(width, ResUtil.getTextWidth(site.getName(), 14));
        int contentWidth = width + space;
        int minWidth = ResUtil.dp2px(120);
        int finalWidth = Math.clamp(contentWidth, minWidth, Math.max(minWidth, maxWidth));
        ViewGroup.LayoutParams params = mBinding.collect.getLayoutParams();
        params.width = finalWidth;
        mBinding.collect.setLayoutParams(params);
    }

    private void search() {
        if (mSites.isEmpty()) return;
        // 2.4.6：站点条一开始就按 SearchSites 顺序（PY 在前、点播源在后）把全部站点建好，结果到了往对应站点里填
        // （以前是结果到了才追加 → 顺序=到达顺序，PY 源常被后来的点播源挤到后面）
        if (mCollectAdapter == null || mViewModel == null) return;
        mHasResultKeys.clear();
        List<Collect> items = new ArrayList<>();
        items.add(Collect.all());
        for (Site site : mSites) items.add(new Collect(site, new ArrayList<>()));
        mCollectAdapter.setItems(items, () -> mViewModel.searchContent(mSites, getKeyword(), false));
    }

    private int getCount() {
        int count = ResUtil.isLand(requireActivity()) ? 2 : 1;
        if (ResUtil.isPad()) count++;
        return count;
    }

    private void setCollect(Result result) {
        try {
            if (result == null || result.getList().isEmpty()) return;
            if (mCollectAdapter == null || mSearchAdapter == null) return;
            if (mCollectAdapter.getPosition() == 0) mSearchAdapter.addAll(result.getList());
            String key = keyOf(result.getList());
            if (key != null) mHasResultKeys.add(key);
            int index = indexOfSite(key);
            if (index < 0) return;
            // 2.5.1：结果同时累计进「全部」页的列表（站点条重建时 mSearchAdapter 从 Collect 列表回填，不累计会显示空白）
            mCollectAdapter.addTo(0, result.getList());
            mCollectAdapter.addTo(index, result.getList());
            if (mCollectAdapter.getPosition() == index && mBinding != null) mSearchAdapter.setItems(mCollectAdapter.getItem(index).getList(), () -> mBinding.recycler.scrollToPosition(0));
        } catch (Exception e) {
            // 2.4.7：单个站点结果异常不把搜索页带崩
            e.printStackTrace();
        }
    }

    /** 2.4.7：从结果列表第 1 条取站点 key（Vod.getSite() 可空）。 */
    private static String keyOf(List<Vod> items) {
        if (items == null || items.isEmpty()) return null;
        Vod vod = items.get(0);
        Site site = vod == null ? null : vod.getSite();
        return site == null ? null : site.getKey();
    }

    /** 2.4.6：站点在站点条里的位置（1 起，0 是「全部」）；找不到返回 -1。 */
    private int indexOfSite(String key) {
        if (mCollectAdapter == null || key == null) return -1;
        List<Collect> items = mCollectAdapter.getItems();
        for (int i = 1; i < items.size(); i++) if (android.text.TextUtils.equals(items.get(i).getSite().getKey(), key)) return i;
        return -1;
    }

    /**
     * 2.5.1（TASK-09）：按「已结束的站 - 有结果的站」重建站点条（仍按 mSites 的 SearchSites 顺序：PY 在前）；
     * 复用旧 Collect 对象（否则会把已填入的结果清掉），传空 Runnable 禁止再次触发搜索。
     */
    private void refreshSiteBar(Set<String> finished) {
        if (mCollectAdapter == null || mSearchAdapter == null || finished == null || mSites == null) return;
        Collect activated = mCollectAdapter.getActivated();
        if (activated == null) return;
        String currentKey = activated.getSite().getKey();
        Map<String, Collect> existing = new HashMap<>();
        for (Collect c : mCollectAdapter.getItems()) existing.put(c.getSite().getKey(), c);
        List<Collect> items = new ArrayList<>();
        items.add(existing.getOrDefault("all", Collect.all()));
        for (Site site : mSites) {
            String key = site.getKey();
            // 未完成或确实有结果的站点才保留；按 mSites 原序，不按到达顺序
            if (!finished.contains(key) || mHasResultKeys.contains(key))
                items.add(existing.getOrDefault(key, new Collect(site, new ArrayList<>())));
        }
        int selected = 0;
        for (int i = 1; i < items.size(); i++) if (items.get(i).getSite().getKey().equals(currentKey)) selected = i;
        items.get(selected).setSelected(true);
        final int target = selected;
        mCollectAdapter.setItems(items, () -> {
            mCollectAdapter.setSelected(target);
            Collect now = mCollectAdapter.getActivated();
            if (now != null) mSearchAdapter.setItems(now.getList());
        });
    }

    private void setSearch(Result result) {
        if (result == null || mCollectAdapter == null || mSearchAdapter == null) return;
        mScroller.endLoading(result);
        Collect activated = mCollectAdapter.getActivated();
        if (activated == null) return;
        boolean same = !result.getList().isEmpty() && activated.getSite().equals(result.getVod().getSite());
        if (same) activated.getList().addAll(result.getList());
        if (same) mSearchAdapter.addAll(result.getList());
    }

    @Override
    public void onItemClick(int position, Collect item) {
        mSearchAdapter.setItems(item.getList(), () -> mBinding.recycler.scrollToPosition(0));
        mCollectAdapter.setSelected(position);
        mScroller.setPage(item.getPage());
    }

    @Override
    public void onItemClick(Vod item) {
        if (item.isAction()) mViewModel.action(item.getSiteKey(), item.getAction());
        else if (item.isFolder()) FolderActivity.start(requireActivity(), item.getSiteKey(), Result.folder(item));
        else VideoActivity.collect(requireActivity(), item.getSiteKey(), item);
    }

    @Override
    public boolean onLoadMore(String page) {
        Collect activated = mCollectAdapter == null ? null : mCollectAdapter.getActivated();
        if (activated == null || mViewModel == null) return false;
        if ("all".equals(activated.getSite().getKey())) return false;
        mViewModel.searchContent(activated.getSite(), getKeyword(), false, page);
        activated.setPage(Integer.parseInt(page));
        return true;
    }

    @Override
    public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
    }

    @Override
    public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
        if (menuItem.getItemId() == android.R.id.home) requireActivity().getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (hidden) requireActivity().removeMenuProvider(this);
        else initMenu();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        App.removeCallbacks(mSiteBarRefresh);
        mViewModel.stopSearch();
        requireActivity().removeMenuProvider(this);
    }
}
