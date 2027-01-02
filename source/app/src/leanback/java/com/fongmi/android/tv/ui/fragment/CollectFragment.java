package com.fongmi.android.tv.ui.fragment;

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.ItemBridgeAdapter;
import androidx.leanback.widget.ListRow;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.Product;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Collect;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.FragmentTypeBinding;
import com.fongmi.android.tv.model.SiteViewModel;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.ui.activity.VodActivity;
import com.fongmi.android.tv.ui.activity.WebActivity;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.custom.CustomRowPresenter;
import com.fongmi.android.tv.ui.custom.CustomScroller;
import com.fongmi.android.tv.ui.custom.CustomSelector;
import com.fongmi.android.tv.ui.presenter.VodPresenter;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.common.collect.Lists;

import java.util.ArrayList;
import java.util.List;

public class CollectFragment extends BaseFragment implements CustomScroller.Callback, VodPresenter.OnClickListener {

    private FragmentTypeBinding mBinding;
    private ArrayObjectAdapter mAdapter;
    private ArrayObjectAdapter mLast;
    private CustomScroller mScroller;
    private SiteViewModel mViewModel;
    private Collect mCollect;
    private String mKeyword;

    public static CollectFragment newInstance(String keyword, Collect collect) {
        Bundle args = new Bundle();
        args.putString("keyword", keyword);
        CollectFragment fragment = new CollectFragment().setCollect(collect);
        fragment.setArguments(args);
        return fragment;
    }

    private String getKeyword() {
        return mKeyword = mKeyword == null ? getArguments().getString("keyword") : mKeyword;
    }

    private CollectFragment setCollect(Collect collect) {
        this.mCollect = collect;
        return this;
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentTypeBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        setRecyclerView();
        setViewModel();
        addVideo(mCollect);
    }

    private void setRecyclerView() {
        CustomSelector selector = new CustomSelector();
        selector.addPresenter(ListRow.class, new CustomRowPresenter(16), VodPresenter.class);
        mBinding.recycler.setAdapter(new ItemBridgeAdapter(mAdapter = new ArrayObjectAdapter(selector)));
        mBinding.recycler.addOnScrollListener(mScroller = new CustomScroller(this));
        // 2.4.1：原来这里还传了 R.id.recycler —— 它经 getActivity().findViewById 找到的是「某个 fragment 的 recycler」
        // （Activity 自己没有这个 id），setUserVisibleHint(false) → moveToTop() 就会对那个 recycler 调 requestFocus，
        // 把焦点从左侧站点列抢走（上下键看起来没反应）。header 只需要 Activity 里的标题 TextView。
        mBinding.recycler.setHeader(getActivity(), R.id.result);
        mBinding.recycler.setVerticalSpacing(ResUtil.dp2px(16));
        // 结果网格最左列按左键：焦点回到左侧站点列
        // 2.4.1：改走 CustomVerticalGridView 的边界键钩子 —— Leanback 网格会把「走不通」的左键自己吞掉（返回 true），
        // 之前挂在 recycler 上的 OnKeyListener 在最左列根本收不到事件 → 左键进不了站点列。
        mBinding.recycler.setOnEdgeKeyListener(event -> {
            if (event.getKeyCode() != android.view.KeyEvent.KEYCODE_DPAD_LEFT) return false;
            View focused = mBinding.recycler.findFocus();
            if (focused == null || focused == mBinding.recycler) return false;
            if (!isLeftmost(focused)) return false;
            if (getActivity() instanceof com.fongmi.android.tv.ui.activity.CollectActivity activity) return activity.focusSites();
            return false;
        });
    }

    /**
     * 2.4.1：判断卡片是否所在行最左一张 —— 直接和同一父容器（行里的 HorizontalGridView）的兄弟比 left。
     * 原来拿 recycler 的 children（是「行容器」，和卡片不在同一个坐标系）比 getTop/getLeft，结果经常误判。
     */
    private static boolean isLeftmost(View focused) {
        android.view.ViewParent parent = focused.getParent();
        if (!(parent instanceof android.view.ViewGroup)) return true;
        android.view.ViewGroup group = (android.view.ViewGroup) parent;
        int left = focused.getLeft();
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child != focused && child.getLeft() < left) return false;
        }
        return true;
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(SiteViewModel.class);
        mViewModel.getAction().observe(getViewLifecycleOwner(), result -> WebActivity.handleAction(requireActivity(), result));
        mViewModel.getResult().observe(this, result -> {
            if (result == null) return;
            mScroller.endLoading(result);
            addVideo(result.getList());
        });
    }

    private boolean checkLastSize(List<Vod> items) {
        if (mLast == null || items.isEmpty()) return false;
        int size = Product.getColumn() - mLast.size();
        if (size == 0) return false;
        size = Math.min(size, items.size());
        mLast.addAll(mLast.size(), items.subList(0, size));
        addVideo(items.subList(size, items.size()));
        return true;
    }

    private void addVideo(Collect collect) {
        if (collect != null) addVideo(collect.getList());
    }

    /** 2.4.6：页面视图已建好（initView 跑过，mAdapter 已创建）才直接 addVideo；没建好的话等 initView 时从 Collect 列表里带出来。 */
    public boolean isReady() {
        return mAdapter != null && getView() != null && getActivity() != null;
    }

    public void addVideo(List<Vod> items) {
        if (mAdapter == null || items == null || items.isEmpty()) return;
        if (checkLastSize(items) || getActivity() == null || getActivity().isFinishing()) return;
        List<ListRow> rows = new ArrayList<>();
        VodPresenter presenter = new VodPresenter(this);
        for (List<Vod> part : Lists.partition(items, Product.getColumn())) rows.add(createVideoRow(part, presenter));
        mAdapter.addAll(mAdapter.size(), rows);
    }

    private ListRow createVideoRow(List<Vod> items, VodPresenter presenter) {
        mLast = new ArrayObjectAdapter(presenter);
        mLast.addAll(0, items);
        return new ListRow(mLast);
    }

    @Override
    public void onItemClick(Vod item) {
        if (item.isAction()) {
            mViewModel.action(item.getSiteKey(), item.getAction());
            return;
        }
        requireActivity().setResult(Activity.RESULT_OK);
        // 2.1.2：点进视频时停掉仍在跑的搜索（否则剩余站点的结果还会继续回来、往后台页面里塞卡片，进播放页就卡）
        if (mViewModel != null) mViewModel.stopSearch();
        if (item.isFolder()) VodActivity.start(requireActivity(), item.getSiteKey(), Result.folder(item));
        else VideoActivity.collect(requireActivity(), item.getSiteKey(), item);
    }

    @Override
    public boolean onLongClick(Vod item) {
        return false;
    }

    @Override
    public boolean onLoadMore(String page) {
        if (mCollect == null || "all".equals(mCollect.getSite().getKey())) return false;
        mViewModel.searchContent(mCollect.getSite(), getKeyword(), false, page);
        return true;
    }

    @Override
    public void setUserVisibleHint(boolean isVisibleToUser) {
        super.setUserVisibleHint(isVisibleToUser);
        if (mBinding != null && !isVisibleToUser) mBinding.recycler.moveToTop();
    }
}
